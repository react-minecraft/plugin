package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureRequest;
import com.g4vrk.react.api.rcp.capture.CaptureSegment;
import com.g4vrk.react.api.rcp.capture.CaptureSignal;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;

/**
 * The capture state of one connection. Used only on the event loop of that connection.
 */
final class ConnectionCapture {

    static final int FORMAT = 1;
    static final int TICKS_PER_SEGMENT = 20;
    static final int MARKER_TICK = 1;
    static final int MARKER_SPAWN = 2;
    static final int MARKER_TOTEM = 3;
    static final int WORLD_CURRENT = 0;
    static final int WORLD_JOIN = 1;
    static final int WORLD_CHANGE = 2;
    static final int WORLD_DEATH = 3;
    private static final int TOTEM_STATUS = 35;
    private static final int SELF_INDEX = 255;
    private static final long NANOS_PER_UNIT = 100_000L;
    private static final long ATTACK_WINDOW = 100_000L;

    private final SegmentWriter writer = new SegmentWriter();
    private final TargetStream targets = new TargetStream(this);
    private final HeldItem[] held = new HeldItem[2];
    private final long connection;
    private final int serverProtocol;
    private final int clientProtocol;
    private final long baseSignals;
    private final MarkerStream markers;
    private final LongSupplier nanos;
    private final long sessionStart;
    private final Consumer<CaptureSegment> output;

    private CaptureRequest request = new CaptureRequest(false, false);
    private boolean recording;
    private boolean active;
    private boolean positionKnown;
    private boolean rotationKnown;
    private boolean inBundle;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private int slot;
    private int attacked = -1;
    private long attackedAt = -ATTACK_WINDOW;
    private int segmentIndex;
    private int ticks;
    private int flags;
    private long segmentSignals;
    private long segmentStart;
    private @Nullable String dimension;
    private int bottom;
    private int height;
    private @Nullable BlockSnapshot volume;

    ConnectionCapture(
            final long connection,
            final int serverProtocol,
            final int clientProtocol,
            final long baseSignals,
            final @NotNull MarkerClock markers,
            final @NotNull LongSupplier nanos,
            final @NotNull IntConsumer markerSender,
            final @NotNull Consumer<CaptureSegment> output
    ) {

        this.connection = connection;
        this.serverProtocol = serverProtocol;
        this.clientProtocol = clientProtocol;
        this.baseSignals = baseSignals;
        this.markers = new MarkerStream(this, markers, markerSender);
        this.nanos = nanos;
        this.sessionStart = nanos.getAsLong();
        this.output = output;

    }

    long connection() {

        return connection;

    }

    @NotNull TargetStream targets() {

        return targets;

    }

    @NotNull MarkerStream markers() {

        return markers;

    }

    long baseSignals() {

        return baseSignals;

    }

    @NotNull CaptureRequest request() {

        return request;

    }

    boolean recording() {

        return recording;

    }

    boolean active() {

        return active;

    }

    boolean crystalNearby() {

        return positionKnown && targets.table().crystalNearby(x, y, z);

    }

    double distanceSquared(
            final double toX,
            final double toY,
            final double toZ
    ) {

        final double dx = toX - x;
        final double dy = toY - y;
        final double dz = toZ - z;
        return positionKnown ? dx * dx + dy * dy + dz * dz : Double.MAX_VALUE;

    }

    boolean strayedFrom(
            final @NotNull BlockSnapshot snapshot
    ) {

        return positionKnown && snapshot.strayed(x, y, z);

    }

    @Nullable String dimension() {

        return dimension;

    }

    int bottom() {

        return bottom;

    }

    int height() {

        return height;

    }

    @Nullable BlockSnapshot volume() {

        return volume;

    }

    /**
     * Starts or stops emitting segments.
     *
     * @param enabled whether the player is recorded
     * @param wanted  what the subscribers ask for
     */
    void record(
            final boolean enabled,
            final @NotNull CaptureRequest wanted
    ) {

        if (request != wanted) {
            if (request.mobs() && !wanted.mobs()) {
                targets.dropMobs();
            }
            if (!wanted.blocks()) {
                volume = null;
            }
            request = wanted;
            if (enabled && recording) {
                segmentSignals |= signals();
            }
        }
        if (enabled && !recording) {
            recording = true;
            startSegment();
        } else if (!enabled && recording) {
            finish();
            recording = false;
            active = false;
            volume = null;
        }

    }

    /**
     * Called every 50 ms: updates the targets, sends the tick marker and ends full segments.
     */
    void tick() {

        if (!recording) {
            return;
        }
        ticks++;
        refresh();
        if (active) {
            markers.send(MARKER_TICK);
        }
        if (ticks >= TICKS_PER_SEGMENT) {
            finish();
            startSegment();
        }

    }

    /**
     * Emits the current segment.
     */
    void finish() {

        if (!recording) {
            return;
        }
        final long now = time();
        if (writer.finish(now)) {
            flags |= CaptureSegment.GAP;
        }
        output.accept(new CaptureSegment(
                connection,
                segmentIndex++,
                FORMAT,
                Duration.ofNanos(segmentStart * NANOS_PER_UNIT),
                Duration.ofNanos((now - segmentStart) * NANOS_PER_UNIT),
                ticks,
                flags,
                segmentSignals,
                serverProtocol,
                clientProtocol,
                writer.bytes()
        ));

    }

    /**
     * Starts an event if the current segment takes it. While nothing is around only movement,
     * teleports, the world, bundle boundaries, marker replies and gaps are recorded.
     *
     * @param kind      the event kind
     * @param cancelled whether another listener cancelled the packet
     * @return the writer to put the fields into and {@link SegmentWriter#end()}, or {@code null}
     */
    @Nullable SegmentWriter open(
            final int kind,
            final boolean cancelled
    ) {

        if (!recording || !active && kind != EventKind.MOVEMENT && kind != EventKind.TELEPORT
                && kind != EventKind.WORLD && kind != EventKind.BUNDLE
                && kind != EventKind.MARKER_ACKED && kind != EventKind.GAP) {
            return null;
        }
        return writer.begin(cancelled ? kind | EventKind.CANCELLED : kind, time()) ? writer : null;

    }

    void gap(
            final int reason,
            final int lost
    ) {

        flags |= CaptureSegment.GAP;
        final SegmentWriter out = open(EventKind.GAP, false);
        if (out != null) {
            out.u8(reason).varInt(lost).end();
        }

    }

    boolean finite(
            final double first,
            final double second,
            final double third
    ) {

        if (Double.isFinite(first) && Double.isFinite(second) && Double.isFinite(third)) {
            return true;
        }
        gap(GapReason.INVALID, 1);
        return false;

    }

    void flag(
            final int bits
    ) {

        flags |= bits;

    }

    void movement(
            final boolean cancelled,
            final boolean hasPosition,
            final double newX,
            final double newY,
            final double newZ,
            final boolean hasRotation,
            final float newYaw,
            final float newPitch,
            final boolean onGround,
            final boolean collision
    ) {

        if (hasPosition && !finite(newX, newY, newZ) || hasRotation && !finite(newYaw, newPitch, 0.0F)) {
            return;
        }
        if (hasPosition) {
            x = newX;
            y = newY;
            z = newZ;
            positionKnown = true;
        }
        if (hasRotation) {
            yaw = newYaw;
            pitch = newPitch;
            rotationKnown = true;
        }
        final SegmentWriter out = open(EventKind.MOVEMENT, cancelled);
        if (out == null) {
            return;
        }
        out.u8((hasPosition ? 1 : 0) | (hasRotation ? 2 : 0) | (onGround ? 4 : 0) | (collision ? 8 : 0));
        if (hasPosition) {
            out.f64(newX).f64(newY).f64(newZ);
        }
        if (hasRotation) {
            out.f32(newYaw).f32(newPitch);
        }
        out.end();

    }

    void attack(
            final boolean cancelled,
            final int entity
    ) {

        attacked = entity;
        attackedAt = time();
        flags |= CaptureSegment.ATTACK;
        final Target target = targets.get(entity);
        if (target != null && target.crystal) {
            flags |= CaptureSegment.CRYSTAL;
        }
        refresh();
        final SegmentWriter out = open(EventKind.ATTACK, cancelled);
        if (out != null) {
            out.varInt(entity).u8(target == null || target.index < 0 ? SELF_INDEX : target.index).end();
        }

    }

    /**
     * @return whether a marker must be sent after the packet of this status
     */
    boolean status(
            final int entity,
            final boolean self,
            final int status
    ) {

        final Target target = self ? null : targets.get(entity);
        if (!self && (target == null || target.index < 0)) {
            return false;
        }
        if (status == TOTEM_STATUS) {
            flags |= CaptureSegment.TOTEM;
        }
        final SegmentWriter out = open(EventKind.ENTITY_STATUS, false);
        if (out != null) {
            out.u8(self ? SELF_INDEX : target.index).u8(status).end();
        }
        return status == TOTEM_STATUS && markers.eventEnabled();

    }

    /**
     * @return whether a marker must be sent after the packet that spawns the target
     */
    boolean spawn(
            final @NotNull Target target
    ) {

        if (targets.get(target.id) != null) {
            destroy(target.id);
        }
        if (!targets.table().add(target)) {
            gap(GapReason.OVERFLOW, 1);
            return false;
        }
        if (!recording || distanceSquared(target.x, target.y, target.z) > TargetTable.RANGE * TargetTable.RANGE) {
            return false;
        }
        refresh();
        if (!target.crystal || target.index < 0) {
            return false;
        }
        flags |= CaptureSegment.CRYSTAL;
        return markers.eventEnabled();

    }

    void destroy(
            final int entity
    ) {

        final Target target = targets.destroy(entity);
        if (target != null && target.crystal) {
            flags |= CaptureSegment.CRYSTAL;
        }

    }

    void bundle() {

        inBundle = !inBundle;
        final SegmentWriter out = open(EventKind.BUNDLE, false);
        if (out != null) {
            out.end();
        }

    }

    /**
     * The client entered a world: its entities and blocks are gone.
     */
    void world(
            final @NotNull String name,
            final int lowest,
            final int blocks,
            final int reason
    ) {

        targets.table().clear();
        volume = null;
        positionKnown = false;
        attacked = -1;
        attackedAt = -ATTACK_WINDOW;
        dimension = name;
        bottom = lowest;
        height = blocks;
        world(reason);

    }

    void slot(
            final boolean cancelled,
            final int selected
    ) {

        slot = selected;
        final SegmentWriter out = open(EventKind.SLOT, cancelled);
        if (out != null) {
            out.u8(selected).end();
        }

    }

    void held(
            final int hand,
            final @NotNull HeldItem item
    ) {

        if (!item.equals(held[hand])) {
            held[hand] = item;
            writeHeld(hand);
        }

    }

    void blocks(
            final @NotNull BlockSnapshot snapshot
    ) {

        if (!request.blocks()) {
            return;
        }
        final SegmentWriter out = open(EventKind.BLOCK_SNAPSHOT, false);
        if (out == null) {
            return;
        }
        snapshot.write(out, dimension == null ? "" : dimension);
        if (out.end()) {
            volume = snapshot;
        }

    }

    void blockChange(
            final int blockX,
            final int blockY,
            final int blockZ,
            final @NotNull String state
    ) {

        if (volume == null || !volume.contains(blockX, blockY, blockZ)) {
            return;
        }
        final SegmentWriter out = open(EventKind.BLOCK_CHANGE, false);
        if (out != null) {
            out.i32(blockX).i32(blockY).i32(blockZ).state(state).end();
        }

    }

    private void refresh() {

        if (!recording) {
            return;
        }
        final boolean attacking = time() - attackedAt < ATTACK_WINDOW;
        final boolean next = attacking || positionKnown && targets.table().nearby(x, y, z);
        if (!active && !next) {
            return;
        }
        active |= next;
        targets.update(next && positionKnown ? targets.table().select(x, y, z, attacking ? attacked : -1) : List.of());
        active = next;

    }

    private void startSegment() {

        writer.reset();
        flags = 0;
        segmentSignals = signals();
        ticks = 0;
        segmentStart = time();
        final boolean attacking = segmentStart - attackedAt < ATTACK_WINDOW;
        active = attacking || positionKnown && targets.table().nearby(x, y, z);
        final List<Target> selected = active && positionKnown
                ? targets.table().select(x, y, z, attacking ? attacked : -1)
                : List.of();
        targets.restart(selected);
        anchor(selected);
        if (dimension != null) {
            world(WORLD_CURRENT);
        }
        writeHeld(0);
        writeHeld(1);

    }

    private void anchor(
            final @NotNull List<Target> selected
    ) {

        if (!writer.begin(EventKind.ANCHOR, segmentStart)) {
            return;
        }
        writer.i64(segmentStart).varInt(markers.clock().lastSent()).varInt(markers.clock().lastAcked())
                .u8((positionKnown ? 1 : 0) | (rotationKnown ? 2 : 0) | (inBundle ? 4 : 0))
                .f64(x).f64(y).f64(z).f32(yaw).f32(pitch).u8(slot).u8(selected.size());
        for (final Target target : selected) {
            writer.u8(target.index).varInt(target.id).string(target.type).f64(target.x).f64(target.y).f64(target.z)
                    .u8(target.pose).f32(target.scale).varInt(target.vehicle + 1);
        }
        writer.end();

    }

    private void world(
            final int reason
    ) {

        final SegmentWriter out = open(EventKind.WORLD, false);
        if (out != null) {
            out.string(dimension).i32(bottom).i32(height).u8(reason).end();
        }

    }

    private void writeHeld(
            final int hand
    ) {

        final HeldItem item = held[hand];
        if (item == null) {
            return;
        }
        final SegmentWriter out = open(EventKind.HELD_ITEM, false);
        if (out != null) {
            out.u8(hand).string(item.type()).f32(item.attackSpeed()).end();
        }

    }

    private long signals() {

        return baseSignals
                | (request.blocks() ? CaptureSignal.BLOCK_SNAPSHOT : 0L)
                | (request.mobs() ? CaptureSignal.MOB : 0L);

    }

    private long time() {

        return (nanos.getAsLong() - sessionStart) / NANOS_PER_UNIT;

    }

}
