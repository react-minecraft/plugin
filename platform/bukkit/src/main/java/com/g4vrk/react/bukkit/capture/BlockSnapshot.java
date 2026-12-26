package com.g4vrk.react.bukkit.capture;

import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The block states around one player. {@link #read} is the only capture code that runs on the
 * region thread.
 *
 * @param minX    lowest block of the volume
 * @param minY    lowest block of the volume
 * @param minZ    lowest block of the volume
 * @param palette the state strings, the first one stands for unknown blocks
 * @param cells   palette numbers ordered by y, z, x
 */
record BlockSnapshot(
        int minX,
        int minY,
        int minZ,
        @NotNull List<String> palette,
        byte @NotNull [] cells
) {

    static final int WIDTH = 17;
    static final int HEIGHT = 9;
    private static final String UNKNOWN = "unknown";
    private static final String OUTSIDE = "minecraft:void_air";

    /**
     * Reads the loaded blocks around a position without loading chunks.
     *
     * @param world   the world, owned by the calling thread
     * @param centerX feet block
     * @param centerY feet block
     * @param centerZ feet block
     * @param bottom  the lowest block of the world
     * @param height  the height of the world
     * @return the snapshot
     */
    static @NotNull BlockSnapshot read(
            final @NotNull World world,
            final int centerX,
            final int centerY,
            final int centerZ,
            final int bottom,
            final int height
    ) {

        final int minX = centerX - WIDTH / 2;
        final int minY = centerY - HEIGHT / 2;
        final int minZ = centerZ - WIDTH / 2;
        final List<String> palette = new ArrayList<>();
        final Map<BlockData, Integer> numbers = new HashMap<>();
        final byte[] cells = new byte[WIDTH * HEIGHT * WIDTH];
        palette.add(UNKNOWN);
        if (minY < bottom || minY + HEIGHT > bottom + height) {
            palette.add(OUTSIDE);
        }

        final int firstChunkX = minX >> 4;
        final int firstChunkZ = minZ >> 4;
        final int columns = ((minX + WIDTH - 1) >> 4) - firstChunkX + 1;
        final int rows = ((minZ + WIDTH - 1) >> 4) - firstChunkZ + 1;
        final boolean[] loaded = new boolean[columns * rows];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                loaded[row * columns + column] = world.isChunkLoaded(firstChunkX + column, firstChunkZ + row);
            }
        }

        for (int y = 0; y < HEIGHT; y++) {
            for (int z = 0; z < WIDTH; z++) {
                final int row = ((minZ + z) >> 4) - firstChunkZ;
                for (int x = 0; x < WIDTH; x++) {
                    final int cell = (y * WIDTH + z) * WIDTH + x;
                    final int blockY = minY + y;
                    if (blockY < bottom || blockY >= bottom + height) {
                        cells[cell] = 1;
                        continue;
                    }
                    final int column = ((minX + x) >> 4) - firstChunkX;
                    if (!loaded[row * columns + column]) {
                        continue;
                    }
                    final BlockData data = world.getBlockAt(minX + x, blockY, minZ + z).getBlockData();
                    Integer number = numbers.get(data);
                    if (number == null) {
                        if (palette.size() >= 256) {
                            continue;
                        }
                        number = palette.size();
                        palette.add(canonical(data.getAsString()));
                        numbers.put(data, number);
                    }
                    cells[cell] = number.byteValue();
                }
            }
        }
        return new BlockSnapshot(minX, minY, minZ, palette, cells);

    }

    /**
     * One spelling for a state: namespaced, with sorted properties.
     *
     * @param state the state string
     * @return the canonical state string
     */
    static @NotNull String canonical(
            final @NotNull String state
    ) {

        final int open = state.indexOf('[');
        String name = open < 0 ? state : state.substring(0, open);
        if (name.indexOf(':') < 0) {
            name = "minecraft:" + name;
        }
        if (open < 0) {
            return name;
        }
        final String[] properties = state.substring(open + 1, state.length() - 1).split(",");
        Arrays.sort(properties);
        return name + '[' + String.join(",", properties) + ']';

    }

    boolean contains(
            final int x,
            final int y,
            final int z
    ) {

        return x >= minX && x < minX + WIDTH && y >= minY && y < minY + HEIGHT && z >= minZ && z < minZ + WIDTH;

    }

    /**
     * @return whether the feet block moved too far from the center of the volume
     */
    boolean strayed(
            final double x,
            final double y,
            final double z
    ) {

        return Math.abs(Math.floor(x) - (minX + WIDTH / 2)) > 4
                || Math.abs(Math.floor(y) - (minY + HEIGHT / 2)) > 2
                || Math.abs(Math.floor(z) - (minZ + WIDTH / 2)) > 4;

    }

    boolean intersectsChunk(
            final int chunkX,
            final int chunkZ
    ) {

        return chunkX >= minX >> 4 && chunkX <= (minX + WIDTH - 1) >> 4
                && chunkZ >= minZ >> 4 && chunkZ <= (minZ + WIDTH - 1) >> 4;

    }

    /**
     * Writes the volume with its cells as runs of equal numbers.
     *
     * @param out       the writer, inside a started event
     * @param dimension the dimension of the volume
     */
    void write(
            final @NotNull SegmentWriter out,
            final @NotNull String dimension
    ) {

        out.string(dimension).i32(minX).i32(minY).i32(minZ).u8(WIDTH).u8(HEIGHT).u8(WIDTH).varInt(palette.size());
        for (final String state : palette) {
            out.string(state);
        }
        int start = 0;
        while (start < cells.length) {
            int end = start + 1;
            while (end < cells.length && cells[end] == cells[start]) {
                end++;
            }
            out.varInt(end - start).u8(cells[start]);
            start = end;
        }

    }

}
