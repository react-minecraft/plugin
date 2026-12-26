package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Writes what happens to the targets of the current segment. A target outside the segment
 * has no index, its changes are only remembered.
 */
final class TargetStream {

    private static final int INDEX_LIMIT = 255;

    private final TargetTable table = new TargetTable();
    private final ConnectionCapture capture;

    private int nextIndex;

    TargetStream(
            final @NotNull ConnectionCapture capture
    ) {

        this.capture = capture;

    }

    @NotNull TargetTable table() {

        return table;

    }

    @Nullable Target get(
            final int entity
    ) {

        return table.get(entity);

    }

    void dropMobs() {

        table.all().removeIf(target -> {
            if (!target.mob) {
                return false;
            }
            if (target.index >= 0) {
                removed(target, 1);
            }
            return true;
        });

    }

    /**
     * Forgets the indexes of the previous segment and assigns them to the first targets of
     * the next one.
     *
     * @param selected the targets the next segment starts with
     */
    void restart(
            final @NotNull List<Target> selected
    ) {

        nextIndex = 0;
        for (final Target target : table.all()) {
            target.index = -1;
        }
        for (final Target target : selected) {
            target.index = nextIndex++;
        }

    }

    /**
     * Writes which targets left and joined the segment.
     *
     * @param selected the targets the segment holds now
     */
    void update(
            final @NotNull List<Target> selected
    ) {

        for (final Target target : table.all()) {
            if (target.index >= 0 && !selected.contains(target)) {
                removed(target, 1);
                target.index = -1;
            }
        }
        for (final Target target : selected) {
            if (target.index < 0) {
                appeared(target);
            }
        }

    }

    /**
     * @return the removed target when it was part of the segment, else {@code null}
     */
    @Nullable Target destroy(
            final int entity
    ) {

        final Target target = table.remove(entity);
        if (target == null || target.index < 0) {
            return null;
        }
        removed(target, 0);
        return target;

    }

    void move(
            final @NotNull Target target,
            final short deltaX,
            final short deltaY,
            final short deltaZ
    ) {

        target.x += deltaX / 4096.0D;
        target.y += deltaY / 4096.0D;
        target.z += deltaZ / 4096.0D;
        final SegmentWriter out = open(target, EventKind.TARGET_MOVED);
        if (out != null) {
            out.u8(target.index).i16(deltaX).i16(deltaY).i16(deltaZ).end();
        }

    }

    void relocate(
            final @NotNull Target target,
            final double x,
            final double y,
            final double z,
            final int relative
    ) {

        if (!capture.finite(x, y, z)) {
            return;
        }
        target.x = (relative & 1) != 0 ? target.x + x : x;
        target.y = (relative & 2) != 0 ? target.y + y : y;
        target.z = (relative & 4) != 0 ? target.z + z : z;
        final SegmentWriter out = open(target, EventKind.TARGET_TELEPORTED);
        if (out != null) {
            out.u8(target.index).f64(x).f64(y).f64(z).varInt(relative).end();
        }

    }

    void pose(
            final @NotNull Target target,
            final int pose
    ) {

        if (target.pose != pose) {
            target.pose = pose;
            state(target, 1);
        }

    }

    void scale(
            final @NotNull Target target,
            final float scale
    ) {

        if (target.scale != scale && capture.finite(scale, 0.0D, 0.0D)) {
            target.scale = scale;
            state(target, 2);
        }

    }

    void passengers(
            final int vehicle,
            final int @NotNull [] passengers
    ) {

        for (final Target target : table.all()) {
            boolean rides = false;
            for (final int passenger : passengers) {
                rides |= passenger == target.id;
            }
            final int current = rides ? vehicle : target.vehicle == vehicle ? -1 : target.vehicle;
            if (current != target.vehicle) {
                target.vehicle = current;
                state(target, 4);
            }
        }

    }

    private void appeared(
            final @NotNull Target target
    ) {

        if (nextIndex >= INDEX_LIMIT) {
            if (nextIndex == INDEX_LIMIT) {
                nextIndex++;
                capture.gap(GapReason.OVERFLOW, 1);
            }
            return;
        }
        target.index = nextIndex++;
        final SegmentWriter out = open(target, EventKind.TARGET_APPEARED);
        if (out != null) {
            out.u8(target.index).varInt(target.id).string(target.type).f64(target.x).f64(target.y).f64(target.z).end();
        }
        final int changed = (target.pose != 0 ? 1 : 0) | (target.scale != 1.0F ? 2 : 0) | (target.vehicle >= 0 ? 4 : 0);
        if (changed != 0) {
            state(target, changed);
        }

    }

    private void removed(
            final @NotNull Target target,
            final int reason
    ) {

        final SegmentWriter out = open(target, EventKind.TARGET_REMOVED);
        if (out != null) {
            out.u8(target.index).varInt(target.id).u8(reason).end();
        }

    }

    private void state(
            final @NotNull Target target,
            final int mask
    ) {

        final SegmentWriter out = open(target, EventKind.TARGET_STATE);
        if (out == null) {
            return;
        }
        out.u8(target.index).u8(mask);
        if ((mask & 1) != 0) {
            out.u8(target.pose);
        }
        if ((mask & 2) != 0) {
            out.f32(target.scale);
        }
        if ((mask & 4) != 0) {
            out.varInt(target.vehicle + 1);
        }
        out.end();

    }

    private @Nullable SegmentWriter open(
            final @NotNull Target target,
            final int kind
    ) {

        return target.index < 0 ? null : capture.open(kind, false);

    }

}
