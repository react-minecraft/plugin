package com.g4vrk.react.bukkit.listener.combat;

import com.g4vrk.react.api.rcp.player.CombatTarget;
import com.g4vrk.react.platform.listener.CoreListenerCallback;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.jetbrains.annotations.NotNull;

/**
 * Forwards Bukkit combat hits against supported targets into React's core callbacks.
 */
public final class BukkitCombatListener implements Listener {

    private static final boolean[] MANNEQUIN_TYPES = buildMannequinTypes();

    private final CoreListenerCallback callbacks;

    public BukkitCombatListener(
            final @NotNull CoreListenerCallback callbacks
    ) {

        this.callbacks = callbacks;

    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(
            final @NotNull EntityDamageByEntityEvent event
    ) {

        if (!(event.getDamager() instanceof final Player damager)) {
            return;
        }
        final Entity victim = event.getEntity();
        if (victim instanceof Player || isMannequin(victim.getType())) {
            callbacks.onCombatHit(damager.getUniqueId(), victim.getEntityId());
        }

    }

    private static boolean isMannequin(
            final @NotNull EntityType type
    ) {

        final int ordinal = type.ordinal();
        return ordinal >= 0 && ordinal < MANNEQUIN_TYPES.length && MANNEQUIN_TYPES[ordinal];

    }

    private static boolean @NotNull [] buildMannequinTypes() {

        final EntityType[] types = EntityType.values();
        final boolean[] flags = new boolean[types.length];
        for (int index = 0; index < types.length; index++) {
            final EntityType type = types[index];
            if (type == EntityType.UNKNOWN) {
                continue;
            }
            try {
                final NamespacedKey key = type.getKey();
                flags[index] = CombatTarget.isMannequinType(key.getNamespace(), key.getKey());
            } catch (final RuntimeException ignored) {
                flags[index] = false;
            }
        }
        return flags;

    }

}
