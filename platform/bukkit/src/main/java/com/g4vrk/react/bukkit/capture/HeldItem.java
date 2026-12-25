package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;

/**
 * An item in one hand.
 *
 * @param type        the item type key
 * @param attackSpeed the attack speed of the player with it, or -1 when unknown
 */
record HeldItem(
        @NotNull String type,
        float attackSpeed
) {
}
