package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The entities of one connection, built only from the packets sent to its client.
 */
final class TargetTable {

    static final double RANGE = 12.0D;
    static final double CRYSTAL_RANGE = 6.0D;
    static final int NEAREST = 8;
    static final int MAX_SELECTED = 32;
    private static final int MAX_TRACKED = 1024;

    private final Map<Integer, Target> targets = new HashMap<>();
    private final List<Target> selection = new ArrayList<>();

    boolean add(
            final @NotNull Target target
    ) {

        if (targets.size() >= MAX_TRACKED && !targets.containsKey(target.id)) {
            return false;
        }
        targets.put(target.id, target);
        return true;

    }

    @Nullable Target get(
            final int id
    ) {

        return targets.get(id);

    }

    @Nullable Target remove(
            final int id
    ) {

        return targets.remove(id);

    }

    void clear() {

        targets.clear();
        selection.clear();

    }

    @NotNull Collection<Target> all() {

        return targets.values();

    }

    boolean nearby(
            final double x,
            final double y,
            final double z
    ) {

        for (final Target target : targets.values()) {
            if (target.distanceSquared(x, y, z) <= RANGE * RANGE) {
                return true;
            }
        }
        return false;

    }

    boolean crystalNearby(
            final double x,
            final double y,
            final double z
    ) {

        for (final Target target : targets.values()) {
            if (target.crystal && target.distanceSquared(x, y, z) <= RANGE * RANGE) {
                return true;
            }
        }
        return false;

    }

    /**
     * The attacked target takes priority over close crystals when the selection is full.
     * The remaining slots go to the nearest others.
     *
     * @param x        player position
     * @param y        player position
     * @param z        player position
     * @param attacked id of the recently attacked entity, or -1
     * @return the selection, reused by the next call
     */
    @NotNull List<Target> select(
            final double x,
            final double y,
            final double z,
            final int attacked
    ) {

        selection.clear();
        int forced = 0;
        for (final Target target : targets.values()) {
            final double distance = target.distanceSquared(x, y, z);
            if (forced(target, distance, attacked)) {
                forced++;
                selection.add(target);
            } else if (distance <= RANGE * RANGE) {
                selection.add(target);
            }
        }
        selection.sort((first, second) -> {
            final int attack = Boolean.compare(second.id == attacked, first.id == attacked);
            if (attack != 0) {
                return attack;
            }
            final double left = first.distanceSquared(x, y, z);
            final double right = second.distanceSquared(x, y, z);
            final int priority = Boolean.compare(forced(second, right, attacked), forced(first, left, attacked));
            return priority != 0 ? priority : Double.compare(left, right);
        });
        final int size = Math.min(selection.size(), Math.min(MAX_SELECTED, Math.max(NEAREST, forced)));
        if (size < selection.size()) {
            selection.subList(size, selection.size()).clear();
        }
        return selection;

    }

    private static boolean forced(
            final @NotNull Target target,
            final double distanceSquared,
            final int attacked
    ) {

        return target.id == attacked || target.crystal && distanceSquared <= CRYSTAL_RANGE * CRYSTAL_RANGE;

    }

}
