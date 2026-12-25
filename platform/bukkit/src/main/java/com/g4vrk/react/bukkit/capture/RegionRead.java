package com.g4vrk.react.bukkit.capture;

import com.cryptomorin.xseries.XAttribute;
import com.g4vrk.react.bukkit.util.BukkitEntityRegion;
import org.bukkit.Location;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What the capture needs from the thread that owns a player: the items in the hands and,
 * on request, the blocks around.
 *
 * @param main    the item in the main hand
 * @param off     the item in the off hand
 * @param blocks  the blocks around the player, or {@code null} when they were not read
 * @param blocked whether the blocks belong to another region
 */
record RegionRead(
        @NotNull HeldItem main,
        @NotNull HeldItem off,
        @Nullable BlockSnapshot blocks,
        boolean blocked
) {

    private static final int SNAPSHOTS_PER_TICK = 4;
    private static final long TICK_NANOS = 50_000_000L;
    private static final ThreadLocal<long[]> BUDGET = ThreadLocal.withInitial(() -> new long[2]);

    /**
     * Reads a player on the thread that owns it.
     *
     * @param player the player
     * @param wanted whether the blocks are needed
     * @param bottom the lowest block of the world
     * @param height the height of the world
     * @return what was read
     */
    static @NotNull RegionRead of(
            final @NotNull Player player,
            final boolean wanted,
            final int bottom,
            final int height
    ) {

        final AttributeInstance speed = player.getAttribute(XAttribute.ATTACK_SPEED.get());
        final HeldItem main = item(
                player.getInventory().getItemInMainHand(),
                speed == null ? -1.0F : (float) speed.getValue()
        );
        final HeldItem off = item(player.getInventory().getItemInOffHand(), -1.0F);

        if (!wanted || !spend()) {
            return new RegionRead(main, off, null, false);
        }
        if (!BukkitEntityRegion.ownsNearbyChunks(player)) {
            return new RegionRead(main, off, null, true);
        }
        final Location location = player.getLocation();
        final BlockSnapshot blocks = BlockSnapshot.read(
                player.getWorld(),
                location.getBlockX(),
                location.getBlockY(),
                location.getBlockZ(),
                bottom,
                height
        );
        return new RegionRead(main, off, blocks, false);

    }

    /**
     * @return whether this region may read one more volume in the current tick
     */
    private static boolean spend() {

        final long[] budget = BUDGET.get();
        final long tick = System.nanoTime() / TICK_NANOS;
        if (budget[0] != tick) {
            budget[0] = tick;
            budget[1] = 0L;
        }
        return budget[1]++ < SNAPSHOTS_PER_TICK;

    }

    private static @NotNull HeldItem item(
            final @NotNull ItemStack stack,
            final float attackSpeed
    ) {

        return new HeldItem(stack.getType().getKey().toString(), attackSpeed);

    }

}
