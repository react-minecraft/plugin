package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

final class WorldStream {

    private final ConnectionCapture capture;

    private @Nullable String dimension;
    private int bottom;
    private int height;
    private @Nullable BlockSnapshot volume;

    WorldStream(
            final @NotNull ConnectionCapture capture
    ) {

        this.capture = capture;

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

    void clearVolume() {

        volume = null;

    }

    void enter(
            final @NotNull String name,
            final int lowest,
            final int blocks,
            final int reason
    ) {

        volume = null;
        dimension = name;
        bottom = lowest;
        height = blocks;
        writeWorld(reason);

    }

    void restart() {

        if (dimension != null) {
            writeWorld(ConnectionCapture.WORLD_CURRENT);
        }

    }

    void blocks(
            final @NotNull BlockSnapshot snapshot
    ) {

        if (!capture.request().blocks()) {
            return;
        }
        final SegmentWriter out = capture.open(EventKind.BLOCK_SNAPSHOT, false);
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
        final SegmentWriter out = capture.open(EventKind.BLOCK_CHANGE, false);
        if (out != null) {
            out.i32(blockX).i32(blockY).i32(blockZ).state(state).end();
        }

    }

    private void writeWorld(
            final int reason
    ) {

        final SegmentWriter out = capture.open(EventKind.WORLD, false);
        if (out != null) {
            out.string(dimension).i32(bottom).i32(height).u8(reason).end();
        }

    }

}
