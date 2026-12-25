package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Writes the events that need no state beyond their own fields. Values that are not finite
 * become a gap.
 */
final class SimpleEvent {

    private SimpleEvent() {

    }

    static void tickEnd(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled
    ) {

        final SegmentWriter out = capture.open(EventKind.TICK_END, cancelled);
        if (out != null) {
            out.end();
        }

    }

    static void input(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int keys
    ) {

        final SegmentWriter out = capture.open(EventKind.INPUT, cancelled);
        if (out != null) {
            out.u8(keys).end();
        }

    }

    static void swing(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int hand
    ) {

        final SegmentWriter out = capture.open(EventKind.SWING, cancelled);
        if (out != null) {
            out.u8(hand).end();
        }

    }

    static void interact(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int entity,
            final int hand,
            final float @Nullable [] point
    ) {

        if (point != null && !capture.finite(point[0], point[1], point[2])) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.INTERACT, cancelled);
        if (out == null) {
            return;
        }
        out.varInt(entity).u8(hand).u8(point == null ? 0 : 1);
        if (point != null) {
            out.f32(point[0]).f32(point[1]).f32(point[2]);
        }
        out.end();

    }

    static void useItem(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int hand,
            final int sequence,
            final boolean rotation,
            final float yaw,
            final float pitch
    ) {

        if (rotation && !capture.finite(yaw, pitch, 0.0F)) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.USE_ITEM, cancelled);
        if (out == null) {
            return;
        }
        out.u8(hand).varInt(sequence).u8(rotation ? 1 : 0);
        if (rotation) {
            out.f32(yaw).f32(pitch);
        }
        out.end();

    }

    static void placement(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int x,
            final int y,
            final int z,
            final int face,
            final float cursorX,
            final float cursorY,
            final float cursorZ,
            final int hand,
            final boolean inside,
            final int sequence
    ) {

        if (!capture.finite(cursorX, cursorY, cursorZ)) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.PLACEMENT, cancelled);
        if (out != null) {
            out.i32(x).i32(y).i32(z).u8(face).f32(cursorX).f32(cursorY).f32(cursorZ)
                    .u8(hand).u8(inside ? 1 : 0).varInt(sequence).end();
        }

    }

    static void digging(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int action,
            final int x,
            final int y,
            final int z,
            final int face,
            final int sequence
    ) {

        final SegmentWriter out = capture.open(EventKind.DIGGING, cancelled);
        if (out != null) {
            out.u8(action).i32(x).i32(y).i32(z).u8(face).varInt(sequence).end();
        }

    }

    static void windowClick(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int window,
            final int slot,
            final int button,
            final int mode
    ) {

        final SegmentWriter out = capture.open(EventKind.WINDOW_CLICK, cancelled);
        if (out != null) {
            out.u8(window).i16(slot).u8(button).u8(mode).end();
        }

    }

    static void windowClose(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int window,
            final boolean client
    ) {

        final SegmentWriter out = capture.open(EventKind.WINDOW_CLOSE, cancelled);
        if (out != null) {
            out.u8(window).u8(client ? 1 : 0).end();
        }

    }

    static void playerAction(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int action
    ) {

        final SegmentWriter out = capture.open(EventKind.PLAYER_ACTION, cancelled);
        if (out != null) {
            out.u8(action).end();
        }

    }

    static void knockback(
            final @NotNull ConnectionCapture capture,
            final double x,
            final double y,
            final double z
    ) {

        if (!capture.finite(x, y, z)) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.KNOCKBACK, false);
        if (out != null) {
            out.f64(x).f64(y).f64(z).end();
        }

    }

    static void teleport(
            final @NotNull ConnectionCapture capture,
            final int id,
            final double x,
            final double y,
            final double z,
            final float yaw,
            final float pitch,
            final int relative
    ) {

        if (!capture.finite(x, y, z) || !capture.finite(yaw, pitch, 0.0F)) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.TELEPORT, false);
        if (out != null) {
            out.u8(0).varInt(id).f64(x).f64(y).f64(z).f32(yaw).f32(pitch).varInt(relative).end();
        }

    }

    static void teleportConfirm(
            final @NotNull ConnectionCapture capture,
            final boolean cancelled,
            final int id
    ) {

        final SegmentWriter out = capture.open(EventKind.TELEPORT, cancelled);
        if (out != null) {
            out.u8(1).varInt(id).end();
        }

    }

    static void blockAck(
            final @NotNull ConnectionCapture capture,
            final int sequence
    ) {

        final SegmentWriter out = capture.open(EventKind.BLOCK_ACK, false);
        if (out != null) {
            out.varInt(sequence).end();
        }

    }

}
