package com.g4vrk.react.bukkit;

import com.g4vrk.react.React;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.PacketEventsAPI;
import com.github.retrooper.packetevents.protocol.player.User;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import io.github.retrooper.packetevents.injector.SpigotChannelInjector;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.lang.reflect.Field;

/**
 * Starts the shared Bukkit runtime and owns an embedded PacketEvents instance when needed.
 */
public final class BukkitRuntime {

    private BukkitRuntime() {

    }

    public static @NotNull Runnable[] initialize(
            final @NotNull JavaPlugin plugin,
            final @NotNull TaskScheduler<Entity> scheduler,
            final @NotNull String platform
    ) {

        PacketEventsAPI<?> packetEvents = PacketEvents.getAPI();
        final boolean embedded = packetEvents == null;
        if (embedded) {
            packetEvents = SpigotPacketEventsBuilder.build(plugin);
        }
        final PacketEventsAPI<?> selected = packetEvents;
        try {
            if (embedded) {
                selected.getSettings().checkForUpdates(false);
                PacketEvents.setAPI(selected);
                selected.load();
            }
            final React react = React.INSTANCE;
            react.initialize(new BukkitPlatform(plugin, scheduler, platform, "react-" + platform));
            return new Runnable[]{() -> {
                if (embedded) {
                    initialize(selected);
                }
                react.load();
            }, () -> {
                try {
                    react.terminate();
                } finally {
                    if (embedded) {
                        selected.terminate();
                    }
                }
            }};
        } catch (final RuntimeException | Error failure) {
            if (embedded) {
                try {
                    selected.terminate();
                } catch (final RuntimeException | Error cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            throw failure;
        }

    }

    /**
     * Starts PacketEvents. When it is started again while a player is leaving (a plugin reboot),
     * its final player mapping loop throws on that player before it marks itself initialized, which
     * would leave a half-injected pipeline behind. Finish that loop here and skip such players.
     */
    private static void initialize(
            final @NotNull PacketEventsAPI<?> api
    ) {

        try {
            api.init();
        } catch (final NullPointerException failure) {
            final StackTraceElement[] trace = failure.getStackTrace();
            if (trace.length == 0 || !trace[0].getClassName().endsWith("SpigotChannelInjector")) {
                throw failure;
            }
            markInitialized(api, failure);
            final SpigotChannelInjector injector = (SpigotChannelInjector) api.getInjector();
            for (final Player player : Bukkit.getOnlinePlayers()) {
                final User user = api.getPlayerManager().getUser(player);
                if (user != null) {
                    injector.updatePlayer(user, player);
                }
            }
        }

    }

    private static void markInitialized(
            final @NotNull PacketEventsAPI<?> api,
            final @NotNull RuntimeException failure
    ) {

        try {
            final Field field = api.getClass().getDeclaredField("initialized");
            field.setAccessible(true);
            field.setBoolean(api, true);
        } catch (final ReflectiveOperationException | RuntimeException reflection) {
            failure.addSuppressed(reflection);
            throw failure;
        }

    }

}
