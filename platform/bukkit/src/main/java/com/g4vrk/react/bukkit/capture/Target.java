package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;

/**
 * One tracked entity as the client was last told about it.
 */
final class Target {

    final int id;
    final String type;
    final boolean crystal;
    final boolean mob;

    double x;
    double y;
    double z;
    int pose;
    float scale = 1.0F;
    int vehicle = -1;

    /**
     * The number of the target in the current segment, or -1 while it is not part of it.
     */
    int index = -1;

    Target(
            final int id,
            final @NotNull String type,
            final boolean crystal,
            final boolean mob
    ) {

        this.id = id;
        this.type = type;
        this.crystal = crystal;
        this.mob = mob;

    }

    double distanceSquared(
            final double fromX,
            final double fromY,
            final double fromZ
    ) {

        final double dx = x - fromX;
        final double dy = y - fromY;
        final double dz = z - fromZ;
        return dx * dx + dy * dy + dz * dz;

    }

}
