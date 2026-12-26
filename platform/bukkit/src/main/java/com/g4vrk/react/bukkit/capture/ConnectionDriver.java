package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureRequest;
import com.g4vrk.react.api.rcp.capture.CaptureSegment;
import com.g4vrk.react.api.rcp.capture.CaptureSignal;
import com.g4vrk.react.api.rcp.player.RCPPlayer;
import com.g4vrk.react.bukkit.util.BukkitBedrockDetector;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPing;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowConfirmation;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelPipeline;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;

/**
 * Runs the capture of one connection on its event loop: the 50 ms timer, the markers and
 * the reads on the thread that owns the player.
 */
final class ConnectionDriver {

    private static final long TICK_MILLIS = 50L;
    private static final long FILTER_LINGER_SECONDS = 10L;
    private static final long REGION_PERIOD = 1_000_000_000L;
    private static final long REGION_TIMEOUT = 5_000_000_000L;
    private static final long SNAPSHOT_AGE = 4_000_000_000L;
    private static final long ANCHOR_MEMORY = 10_000_000_000L;
    private static final String ANCHOR_ITEM = "minecraft:respawn_anchor";

    private final BukkitPacketCapture owner;
    private final User user;
    private final Channel channel;
    private final UUID uuid;
    private final boolean ignored;
    private final ConnectionCapture capture;
    private final IntConsumer replies;

    private volatile boolean closed;
    private @Nullable ChannelFutureListener disconnect;
    private @Nullable ScheduledFuture<?> timer;
    private final @Nullable MarkerFilter filter;
    private @Nullable Player player;
    private @Nullable RCPPlayer recorded;
    private @Nullable String worldName;
    private @Nullable HeldItem main;
    private @Nullable HeldItem off;
    private boolean emitted;
    private boolean stale;
    private boolean regionPending;
    private boolean regionDue = true;
    private long regionRead;
    private long regionAt = System.nanoTime() - REGION_PERIOD;
    private long snapshotAt = System.nanoTime() - SNAPSHOT_AGE;
    private long anchorAt = System.nanoTime() - ANCHOR_MEMORY;

    private ConnectionDriver(
            final @NotNull BukkitPacketCapture owner,
            final @NotNull User user,
            final @NotNull Channel channel,
            final @NotNull UUID uuid,
            final long connection
    ) {

        this.owner = owner;
        this.user = user;
        this.channel = channel;
        this.uuid = uuid;
        this.ignored = BukkitBedrockDetector.isBedrockPlayer(uuid);

        final ServerVersion server = PacketEvents.getAPI().getServerManager().getVersion();
        final ClientVersion client = user.getClientVersion();
        final boolean wide = server.isNewerThanOrEquals(ServerVersion.V_1_17)
                && client.isNewerThanOrEquals(ClientVersion.V_1_17);
        this.filter = ignored ? null : install(wide);
        final MarkerClock clock = filter == null ? new MarkerClock(wide) : filter.clock();
        this.capture = new ConnectionCapture(
                connection,
                server.getProtocolVersion(),
                client.getProtocolVersion(),
                signals(server.toClientVersion(), client, filter != null),
                clock,
                System::nanoTime,
                this::sendMarker,
                this::emit
        );
        this.replies = result -> capture.markers().reply(result);
        if (filter != null) {
            filter.replies(replies);
        }

    }

    static @Nullable ConnectionDriver open(
            final @NotNull BukkitPacketCapture owner,
            final @NotNull User user,
            final @NotNull Channel channel,
            final @NotNull UUID uuid,
            final long connection,
            final @NotNull CaptureRequest request
    ) {

        final ConnectionDriver driver = new ConnectionDriver(owner, user, channel, uuid, connection);
        driver.capture.record(false, request);
        if (driver.ignored) {
            driver.disconnect = future -> owner.forget(user, driver);
            channel.closeFuture().addListener(driver.disconnect);
        } else {
            try {
                driver.timer = channel.eventLoop().scheduleAtFixedRate(
                        driver::tick,
                        TICK_MILLIS,
                        TICK_MILLIS,
                        TimeUnit.MILLISECONDS
                );
            } catch (final RejectedExecutionException failure) {
                driver.shutdown();
                owner.failed("capture timer", failure);
                return null;
            }
        }
        return driver;

    }

    /**
     * The signals the versions of a connection allow, without the ones subscribers ask for.
     *
     * @param server  the version of the server
     * @param client  the version of the client
     * @param markers whether markers can be matched
     * @return the signal bits
     */
    static long signals(
            final @NotNull ClientVersion server,
            final @NotNull ClientVersion client,
            final boolean markers
    ) {

        final ClientVersion oldest = client.isOlderThan(server) ? client : server;
        final ClientVersion newest = client.isOlderThan(server) ? server : client;
        long signals = markers ? CaptureSignal.MARKER | CaptureSignal.EVENT_MARKER : 0L;
        if (oldest.isNewerThanOrEquals(ClientVersion.V_1_14)) {
            signals |= CaptureSignal.CURSOR;
        }
        if (oldest.isNewerThanOrEquals(ClientVersion.V_1_19)) {
            signals |= CaptureSignal.SEQUENCE | CaptureSignal.BLOCK_ACK;
        }
        if (oldest.isNewerThanOrEquals(ClientVersion.V_1_19_4)) {
            signals |= CaptureSignal.BUNDLE;
        }
        if (oldest.isNewerThanOrEquals(ClientVersion.V_1_21)) {
            signals |= CaptureSignal.USE_ROTATION;
        }
        if (oldest.isNewerThanOrEquals(ClientVersion.V_1_21_2)) {
            signals |= CaptureSignal.TICK_END | CaptureSignal.INPUT;
        }
        if (newest.isOlderThan(ClientVersion.V_26_3)) {
            signals |= CaptureSignal.SWING_HAND;
        }
        return signals;

    }

    @NotNull ConnectionCapture capture() {

        return capture;

    }

    boolean ignored() {

        return ignored;

    }

    boolean inEventLoop() {

        return channel.eventLoop().inEventLoop();

    }

    boolean has(
            final long signal
    ) {

        return (capture.baseSignals() & signal) != 0L;

    }

    void seen(
            final @Nullable Object current
    ) {

        if (current != player && current instanceof Player handle) {
            player = handle;
        }

    }

    boolean self(
            final int entity
    ) {

        final int own = user.getEntityId();
        if (own >= 0) {
            return own == entity;
        }
        return player != null && player.getEntityId() == entity;

    }

    /**
     * The client entered a world.
     *
     * @param dimension the dimension key
     * @param bottom    the lowest block
     * @param height    the height
     * @param name      the server name of the world, never recorded
     * @param joined    whether this is a join
     */
    void world(
            final @NotNull String dimension,
            final int bottom,
            final int height,
            final @Nullable String name,
            final boolean joined
    ) {

        final int reason;
        if (joined) {
            reason = ConnectionCapture.WORLD_JOIN;
        } else if (name != null && name.equals(worldName)) {
            reason = ConnectionCapture.WORLD_DEATH;
        } else {
            reason = ConnectionCapture.WORLD_CHANGE;
        }
        worldName = name;
        invalidateRegion();
        stale = false;
        snapshotAt = System.nanoTime() - SNAPSHOT_AGE;
        anchorAt = System.nanoTime() - ANCHOR_MEMORY;
        capture.world(dimension, bottom, height, reason);

    }

    void slotChanged() {

        regionDue = true;

    }

    void chunkSent(
            final int chunkX,
            final int chunkZ
    ) {

        final BlockSnapshot volume = capture.volume();
        if (volume != null && volume.intersectsChunk(chunkX, chunkZ)) {
            stale = true;
        }

    }

    void anchorSeen() {

        anchorAt = System.nanoTime();
        capture.flag(CaptureSegment.ANCHOR);

    }

    boolean holdsAnchor(
            final int hand
    ) {

        final HeldItem item = hand == 0 ? main : off;
        return item != null && ANCHOR_ITEM.equals(item.type());

    }

    /**
     * Keeps the reason with its packet even when several writes complete in one flush.
     */
    void markAfter(
            final @NotNull PacketSendEvent event,
            final int reason
    ) {

        event.getTasksAfterSend().add(() -> channel.eventLoop().execute(() -> sendScheduled(reason)));

    }

    /**
     * Removes the filter and stops the timer from any thread, for the shutdown of the plugin.
     */
    void shutdown() {

        closed = true;
        cancel();
        if (disconnect != null) {
            channel.closeFuture().removeListener(disconnect);
        }
        final MarkerFilter installed = filter;
        if (installed != null && channel.pipeline().context(installed) != null) {
            channel.pipeline().remove(installed);
        }

    }

    private void sendScheduled(
            final int reason
    ) {

        if (!closed && channel.isActive() && user.getEncoderState() == ConnectionState.PLAY && capture.active()) {
            capture.markers().send(reason);
        }

    }

    private void sendMarker(
            final int id
    ) {

        if (capture.markers().clock().wide()) {
            user.sendPacket(new WrapperPlayServerPing(id));
        } else {
            user.sendPacket(new WrapperPlayServerWindowConfirmation(0, (short) id, false));
        }

    }

    private void emit(
            final @NotNull CaptureSegment segment
    ) {

        final RCPPlayer current = recorded;
        if (current != null) {
            emitted = true;
            owner.dispatch(current, segment);
        }

    }

    private void tick() {

        if (closed) {
            return;
        }
        try {
            if (!channel.isActive()) {
                quit();
                return;
            }
            final CaptureRequest request = owner.request();
            if (request == null) {
                retire();
                return;
            }
            final RCPPlayer current = owner.player(uuid);
            if (current != null) {
                recorded = current;
            }
            final boolean enabled = current != null && current.checked()
                    && user.getDecoderState() == ConnectionState.PLAY
                    && user.getEncoderState() == ConnectionState.PLAY;
            if (!enabled && capture.recording()) {
                invalidateRegion();
            }
            capture.record(enabled, request);
            if (enabled) {
                capture.tick();
                readRegion();
            }
        } catch (final RuntimeException | LinkageError failure) {
            owner.failed("tick", failure);
        }

    }

    private void quit() {

        closed = true;
        cancel();
        capture.record(false, capture.request());
        if (emitted) {
            owner.ended(uuid, capture.connection());
        }
        owner.forget(user, this);

    }

    private void retire() {

        closed = true;
        cancel();
        owner.forget(user, this);
        final MarkerFilter installed = filter;
        if (installed != null) {
            installed.detach(replies);
            final ChannelPipeline pipeline = channel.pipeline();
            channel.eventLoop().schedule(() -> {
                if (installed.idle() && pipeline.context(installed) != null) {
                    pipeline.remove(installed);
                }
            }, FILTER_LINGER_SECONDS, TimeUnit.SECONDS);
        }

    }

    private void cancel() {

        final ScheduledFuture<?> running = timer;
        if (running != null) {
            running.cancel(false);
        }

    }

    private @Nullable MarkerFilter install(
            final boolean wide
    ) {

        try {
            final ChannelPipeline pipeline = channel.pipeline();
            if (pipeline.get(MarkerFilter.NAME) instanceof MarkerFilter existing) {
                return existing;
            }
            if (pipeline.get(MarkerFilter.NAME) != null) {
                pipeline.remove(MarkerFilter.NAME);
            }
            final PacketType.Play.Client reply = wide
                    ? PacketType.Play.Client.PONG
                    : PacketType.Play.Client.WINDOW_CONFIRMATION;
            final int packetId = reply.getId(user.getClientVersion());
            if (packetId < 0) {
                return null;
            }
            final User connectionUser = user;
            final MarkerFilter created = new MarkerFilter(
                    packetId,
                    new MarkerClock(wide),
                    () -> connectionUser.getDecoderState() == ConnectionState.PLAY
            );
            pipeline.addBefore(PacketEvents.DECODER_NAME, MarkerFilter.NAME, created);
            return created;
        } catch (final RuntimeException | LinkageError failure) {
            owner.failed("marker filter", failure);
            return null;
        }

    }

    private void invalidateRegion() {

        regionRead++;
        regionPending = false;
        regionDue = true;

    }

    private void readRegion() {

        final Player target = player;
        if (closed || target == null || !capture.active()) {
            return;
        }
        final long now = System.nanoTime();
        if (regionPending && now - regionAt < REGION_TIMEOUT) {
            return;
        }
        if (!regionDue && now - regionAt < REGION_PERIOD) {
            return;
        }
        regionDue = false;
        regionPending = true;
        regionAt = now;
        final boolean blocks = wantsBlocks(now);
        final long generation = ++regionRead;
        final int bottom = capture.bottom();
        final int height = capture.height();
        owner.onRegion(target, () -> {
            if (closed) {
                return;
            }
            final RegionRead read = RegionRead.of(target, blocks, bottom, height);
            channel.eventLoop().execute(() -> apply(generation, read));
        });

    }

    private boolean wantsBlocks(
            final long now
    ) {

        if (!capture.request().blocks() || capture.dimension() == null || now - snapshotAt < REGION_PERIOD) {
            return false;
        }
        if (!capture.crystalNearby() && now - anchorAt >= ANCHOR_MEMORY && !explosive(main) && !explosive(off)) {
            return false;
        }
        final BlockSnapshot volume = capture.volume();
        return stale || volume == null || now - snapshotAt >= SNAPSHOT_AGE || capture.strayedFrom(volume);

    }

    private static boolean explosive(
            final @Nullable HeldItem item
    ) {

        if (item == null) {
            return false;
        }
        return ANCHOR_ITEM.equals(item.type())
                || "minecraft:end_crystal".equals(item.type())
                || "minecraft:glowstone".equals(item.type());

    }

    private void apply(
            final long generation,
            final @NotNull RegionRead read
    ) {

        if (closed || generation != regionRead || !capture.recording()) {
            return;
        }
        regionPending = false;
        main = read.main();
        off = read.off();
        capture.held(0, read.main());
        capture.held(1, read.off());
        if (!capture.request().blocks()) {
            return;
        }
        if (read.blocked()) {
            capture.gap(GapReason.REGION, 0);
        } else if (read.blocks() != null) {
            capture.blocks(read.blocks());
            snapshotAt = System.nanoTime();
            stale = false;
        }

    }

}
