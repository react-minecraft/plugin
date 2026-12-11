package com.g4vrk.react.bukkit.util;

import com.g4vrk.react.api.platform.ServerSnapshot;
import org.bukkit.Server;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Reads the server list state from a Bukkit-derived server.
 */
public final class BukkitServerSnapshot {

    private BukkitServerSnapshot() {

    }

    /**
     * Captures the state from the global server thread.
     *
     * @param server the running server
     * @return the snapshot
     */
    public static @NotNull ServerSnapshot capture(final @NotNull Server server) {

        return new ServerSnapshot(
                server.getOnlinePlayers().size(),
                server.getMaxPlayers(),
                server.getMotd(),
                minecraftVersion(server.getBukkitVersion()),
                tps(server),
                mspt(server)
        );

    }

    static @NotNull String minecraftVersion(final @NotNull String bukkitVersion) {

        final int separator = bukkitVersion.indexOf('-');
        return separator > 0 ? bukkitVersion.substring(0, separator) : bukkitVersion;

    }

    /**
     * Paper reports {@code getTPS()} as the 1, 5 and 15 minute averages; Spigot has none and Folia refuses it.
     */
    private static @Nullable Double tps(final @NotNull Server server) {

        try {
            final Method method = server.getClass().getMethod("getTPS");
            if (method.invoke(server) instanceof double[] averages && averages.length > 0) {
                return averages[0];
            }
        } catch (final ReflectiveOperationException | RuntimeException notReported) {
            return null;
        }
        return null;

    }

    /**
     * Paper reports {@code getAverageTickTime()} in milliseconds; Spigot has none and Folia refuses it.
     */
    private static @Nullable Double mspt(final @NotNull Server server) {

        try {
            final Method method = server.getClass().getMethod("getAverageTickTime");
            if (method.invoke(server) instanceof Double average) {
                return average;
            }
        } catch (final ReflectiveOperationException | RuntimeException notReported) {
            return null;
        }
        return null;

    }

}
