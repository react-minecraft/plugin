package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureRequest;
import com.g4vrk.react.api.rcp.capture.CaptureSegment;
import com.g4vrk.react.api.rcp.capture.CaptureSignal;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConnectionCaptureTest {

    private static final CaptureRequest REQUEST = new CaptureRequest(false, true);

    private final AtomicLong nanos = new AtomicLong();
    private final List<CaptureSegment> segments = new ArrayList<>();
    private final List<Integer> markers = new ArrayList<>();
    private final MarkerClock clock = new MarkerClock(true);
    private final ConnectionCapture capture = capture(CaptureSignal.MARKER | CaptureSignal.EVENT_MARKER);

    private @NotNull ConnectionCapture capture(
            final long signals
    ) {

        return new ConnectionCapture(
                7L,
                754,
                754,
                signals,
                clock,
                nanos::get,
                markers::add,
                segments::add
        );

    }

    @Test
    void missingFilterDisablesEventAndTickMarkers() {

        final ConnectionCapture unfiltered = capture(0L);
        unfiltered.record(true, REQUEST);
        unfiltered.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        assertFalse(unfiltered.spawn(target(5, "minecraft:end_crystal", true, 2.0D)));
        assertFalse(unfiltered.status(1, true, 35));
        unfiltered.tick();

        assertTrue(unfiltered.active());
        assertTrue(markers.isEmpty());
        assertEquals(0, clock.lastSent());

    }

    @Test
    void keepsBothMarkersBeforeTheFirstWriteCompletes() {

        capture.record(true, REQUEST);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.spawn(target(6, "minecraft:player", false, 3.0D));
        assertTrue(capture.spawn(target(5, "minecraft:end_crystal", true, 2.0D)));
        assertTrue(capture.status(6, false, 35));
        capture.markers().send(ConnectionCapture.MARKER_SPAWN);
        capture.markers().send(ConnectionCapture.MARKER_TOTEM);
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(List.of(1, ConnectionCapture.MARKER_SPAWN), events.get(events.size() - 2).fields());
        assertEquals(List.of(2, ConnectionCapture.MARKER_TOTEM), events.get(events.size() - 1).fields());

    }

    @Test
    void bundleOpeningPrecedesActivationAndReusedIdReplacesTarget() {

        capture.record(true, REQUEST);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.bundle();
        capture.spawn(target(5, "minecraft:player", false, 2.0D));
        capture.spawn(target(5, "minecraft:end_crystal", true, 3.0D));
        capture.bundle();
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(List.of(
                EventKind.ANCHOR, EventKind.MOVEMENT, EventKind.BUNDLE, EventKind.TARGET_APPEARED,
                EventKind.TARGET_REMOVED, EventKind.TARGET_APPEARED, EventKind.BUNDLE
        ), events.stream().map(SegmentDecoder.Event::kind).toList());
        assertEquals(List.of(0, 5, 0), events.get(4).fields());

    }

    @Test
    void disabledBlocksDiscardVolumeAndLateSnapshot() {

        capture.record(true, REQUEST);
        capture.attack(false, 5);
        final BlockSnapshot snapshot = new BlockSnapshot(-8, 60, -8, List.of("unknown", "minecraft:stone"), cells());
        capture.blocks(snapshot);
        capture.record(true, new CaptureRequest(false, false));
        capture.blocks(snapshot);
        capture.blockChange(0, 64, 0, "minecraft:air");
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(1L, events.stream().filter(event -> event.kind() == EventKind.BLOCK_SNAPSHOT).count());
        assertTrue(events.stream().noneMatch(event -> event.kind() == EventKind.BLOCK_CHANGE));
        assertEquals(CaptureSignal.BLOCK_SNAPSHOT, segments.get(0).signals() & CaptureSignal.BLOCK_SNAPSHOT);

    }

    @Test
    void disablingMobsRemovesOnlyOptionalTargets() {

        capture.record(true, new CaptureRequest(true, false));
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.spawn(target(5, "minecraft:player", false, 2.0D));
        final Target mob = new Target(6, "minecraft:zombie", false, true);
        mob.y = 64.0D;
        capture.spawn(mob);
        capture.record(true, REQUEST);
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        final SegmentDecoder.Event removal = events.get(events.size() - 1);
        assertEquals(EventKind.TARGET_REMOVED, removal.kind());
        assertEquals(List.of(1, 6, 1), removal.fields());
        assertEquals(1, capture.targets().table().all().size());
        assertEquals(CaptureSignal.MOB, segments.get(0).signals() & CaptureSignal.MOB);

    }

    @Test
    void exhaustedTargetIndexesReportOneGap() {

        capture.record(true, REQUEST);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        for (int id = 1; id <= 256; id++) {
            capture.spawn(target(id, "minecraft:player", false, 2.0D));
            capture.destroy(id);
        }
        capture.tick();
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(255L, events.stream().filter(event -> event.kind() == EventKind.TARGET_APPEARED).count());
        assertEquals(1L, events.stream().filter(event -> event.kind() == EventKind.GAP).count());
        assertEquals(CaptureSegment.GAP, segments.get(0).flags() & CaptureSegment.GAP);

    }

    @Test
    void writesAndReadsEveryKind() {

        capture.record(true, REQUEST);
        capture.world("minecraft:overworld", 0, 256, ConnectionCapture.WORLD_JOIN);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, true, 10.0F, 20.0F, true, false);
        assertTrue(capture.spawn(target(5, "minecraft:end_crystal", true, 2.0D)));
        capture.markers().send(ConnectionCapture.MARKER_SPAWN);
        capture.tick();
        capture.markers().reply(clock.reply(markers.get(0)));

        SimpleEvent.tickEnd(capture, false);
        SimpleEvent.input(capture, false, 5);
        capture.attack(true, 5);
        SimpleEvent.swing(capture, false, 0);
        SimpleEvent.interact(capture, false, 5, 0, new float[]{1.0F, 2.0F, 3.0F});
        SimpleEvent.useItem(capture, false, 0, 1, true, 1.0F, 2.0F);
        SimpleEvent.placement(capture, false, 1, 2, 3, 1, 0.5F, 1.0F, 0.5F, 0, false, 2);
        SimpleEvent.digging(capture, false, 0, 1, 2, 3, 1, 3);
        capture.slot(false, 4);
        SimpleEvent.windowClick(capture, false, 1, -999, 0, 4);
        SimpleEvent.windowClose(capture, false, 1, true);
        SimpleEvent.playerAction(capture, false, 2);
        capture.targets().move(capture.targets().get(5), (short) 4096, (short) 0, (short) 0);
        capture.targets().relocate(capture.targets().get(5), 3.0D, 64.0D, 0.0D, 0);
        capture.targets().pose(capture.targets().get(5), 3);
        SimpleEvent.knockback(capture, 0.1D, 0.2D, 0.3D);
        SimpleEvent.teleport(capture, 1, 0.0D, 64.0D, 0.0D, 0.0F, 0.0F, 0);
        SimpleEvent.teleportConfirm(capture, false, 1);
        capture.status(1, true, 9);
        capture.bundle();
        capture.bundle();
        SimpleEvent.blockAck(capture, 3);
        capture.held(0, new HeldItem("minecraft:end_crystal", 4.0F));
        capture.blocks(new BlockSnapshot(-8, 60, -8, List.of("unknown", "minecraft:obsidian"), cells()));
        capture.blockChange(0, 64, 0, "minecraft:obsidian");
        capture.blockChange(1, 64, 0, "minecraft:obsidian");
        capture.destroy(5);
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        for (final int kind : new int[]{
                EventKind.ANCHOR, EventKind.MOVEMENT, EventKind.TICK_END, EventKind.INPUT, EventKind.ATTACK,
                EventKind.SWING, EventKind.INTERACT, EventKind.USE_ITEM, EventKind.PLACEMENT, EventKind.DIGGING,
                EventKind.SLOT, EventKind.WINDOW_CLICK, EventKind.WINDOW_CLOSE, EventKind.PLAYER_ACTION,
                EventKind.MARKER_SENT, EventKind.MARKER_ACKED, EventKind.TARGET_APPEARED, EventKind.TARGET_MOVED,
                EventKind.TARGET_TELEPORTED, EventKind.TARGET_REMOVED, EventKind.TARGET_STATE, EventKind.KNOCKBACK,
                EventKind.TELEPORT, EventKind.ENTITY_STATUS, EventKind.BUNDLE, EventKind.BLOCK_ACK,
                EventKind.BLOCK_CHANGE, EventKind.BLOCK_SNAPSHOT, EventKind.WORLD, EventKind.HELD_ITEM
        }) {
            assertTrue(events.stream().anyMatch(event -> event.kind() == kind), "kind " + kind);
        }
        assertTrue(events.stream().anyMatch(event -> event.kind() == EventKind.ATTACK && event.cancelled()));
        final int expected = CaptureSegment.ATTACK | CaptureSegment.CRYSTAL;
        assertEquals(expected, segments.get(0).flags() & expected);

    }

    @Test
    void segmentNeedsNoPreviousOne() {

        capture.record(true, REQUEST);
        capture.world("minecraft:the_nether", 0, 256, ConnectionCapture.WORLD_CHANGE);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.spawn(target(5, "minecraft:player", false, 3.0D));
        capture.held(0, new HeldItem("minecraft:netherite_sword", 1.6F));
        capture.blocks(new BlockSnapshot(-8, 60, -8, List.of("unknown"), new byte[17 * 9 * 17]));
        capture.blockChange(0, 64, 0, "minecraft:glowstone");
        for (int i = 0; i < ConnectionCapture.TICKS_PER_SEGMENT; i++) {
            nanos.addAndGet(50_000_000L);
            capture.tick();
        }
        capture.blockChange(0, 64, 0, "minecraft:glowstone");
        capture.finish();

        assertEquals(2, segments.size());
        assertEquals(1, segments.get(1).index());
        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(1));
        assertEquals(EventKind.ANCHOR, events.get(0).kind());
        assertEquals(EventKind.WORLD, events.get(1).kind());
        assertEquals("minecraft:the_nether", events.get(1).fields().get(0));
        assertTrue(events.stream().anyMatch(event -> event.kind() == EventKind.HELD_ITEM));
        assertTrue(events.stream().anyMatch(event -> event.kind() == EventKind.BLOCK_CHANGE
                && event.fields().contains("minecraft:glowstone")));

    }

    @Test
    void nonFiniteRotationBecomesGap() {

        capture.record(true, REQUEST);
        capture.movement(false, false, 0.0D, 0.0D, 0.0D, true, Float.NaN, 0.0F, true, false);
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertTrue(events.stream().noneMatch(event -> event.kind() == EventKind.MOVEMENT));
        assertEquals(GapReason.INVALID, events.get(events.size() - 1).fields().get(0));
        assertEquals(CaptureSegment.GAP, segments.get(0).flags() & CaptureSegment.GAP);

    }

    @Test
    void spamIsCappedWithGap() {

        capture.record(true, REQUEST);
        for (int i = 0; i < 10_000; i++) {
            capture.movement(false, true, i, 64.0D, 0.0D, true, 0.0F, 0.0F, true, false);
        }
        capture.finish();

        final CaptureSegment segment = segments.get(0);
        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segment);
        assertTrue(events.size() <= SegmentWriter.MAX_EVENTS + 1);
        assertTrue(segment.data().remaining() <= SegmentWriter.LIMIT + 16);
        assertEquals(EventKind.GAP, events.get(events.size() - 1).kind());
        assertEquals(CaptureSegment.GAP, segment.flags() & CaptureSegment.GAP);

    }

    @Test
    void recordingStartedMidGameKnowsStateAndTargets() {

        capture.record(false, REQUEST);
        capture.world("minecraft:overworld", 0, 256, ConnectionCapture.WORLD_JOIN);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.spawn(target(5, "minecraft:player", false, 3.0D));
        assertTrue(segments.isEmpty());

        capture.record(true, REQUEST);
        capture.attack(false, 99);
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(1, events.get(0).fields().get(10));
        final SegmentDecoder.Event attack = events.stream()
                .filter(event -> event.kind() == EventKind.ATTACK)
                .findFirst()
                .orElseThrow();
        assertEquals(List.of(99, 255), attack.fields());

    }

    @Test
    void stoppingEmitsThePartialSegment() {

        capture.record(true, REQUEST);
        capture.tick();
        capture.tick();
        capture.record(false, REQUEST);
        capture.tick();
        capture.record(false, REQUEST);

        assertEquals(1, segments.size());
        assertEquals(2, segments.get(0).ticks());
        assertEquals(7L, segments.get(0).connection());

    }

    @Test
    void idleSegmentHoldsOnlyAnchorAndMovement() {

        capture.record(true, REQUEST);
        SimpleEvent.swing(capture, false, 0);
        capture.movement(false, true, 0.5D, 64.0D, 0.5D, false, 0.0F, 0.0F, true, false);
        capture.tick();
        capture.finish();

        final List<SegmentDecoder.Event> events = SegmentDecoder.decode(segments.get(0));
        assertEquals(List.of(EventKind.ANCHOR, EventKind.MOVEMENT), events.stream().map(SegmentDecoder.Event::kind).toList());
        assertTrue(markers.isEmpty());

    }

    private static @NotNull Target target(
            final int id,
            final @NotNull String type,
            final boolean crystal,
            final double x
    ) {

        final Target target = new Target(id, type, crystal, false);
        target.x = x;
        target.y = 64.0D;
        target.z = 0.5D;
        return target;

    }

    private static byte @NotNull [] cells() {

        final byte[] cells = new byte[17 * 9 * 17];
        cells[0] = 1;
        return cells;

    }

}
