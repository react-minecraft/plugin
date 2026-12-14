package com.g4vrk.react.bukkit.command;

import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.TickSchedule;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.incendo.cloud.Command;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.internal.CommandRegistrationHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Refreshes supported Bukkit command dispatchers when extensions change the Cloud tree.
 */
final class BukkitCommandTreeRefresh implements Consumer<String> {

    private static final @Nullable Method UPDATE_PLAYER_COMMANDS = findMethod(Player.class, "updateCommands");

    private final Plugin plugin;
    private final CommandManager<PlatformSender> manager;
    private final TaskScheduler<PlatformPlayer> scheduler;
    private final CommandSendDrain sendDrain;
    private final SilentCommandInsert silentInsert;
    private final @Nullable Method syncCommands;
    private final boolean nativeTree;
    private final Set<String> labels = new HashSet<>();
    private boolean queued;

    BukkitCommandTreeRefresh(
            final @NotNull Plugin plugin,
            final @NotNull CommandManager<PlatformSender> manager,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler,
            final @NotNull CommandSendDrain sendDrain,
            final @NotNull SilentCommandInsert silentInsert,
            final boolean nativeTree
    ) {

        this.plugin = plugin;
        this.nativeTree = nativeTree;
        this.manager = manager;
        this.scheduler = scheduler;
        this.sendDrain = sendDrain;
        this.silentInsert = silentInsert;
        this.syncCommands = legacySync(plugin.getServer());

    }

    @Override
    public void accept(
            final @NotNull String label
    ) {

        synchronized (manager) {
            if (!plugin.isEnabled() || (syncCommands == null && !nativeTree)) {
                return;
            }
            if (nativeTree) {
                labels.add(label);
            }
            if (queued) {
                return;
            }
            queued = true;
            try {
                scheduler.schedule(this::refresh, TickSchedule.instant());
            } catch (final IllegalPluginAccessException stopped) {
                queued = false;
                if (plugin.isEnabled()) {
                    throw stopped;
                }
            }
        }

    }

    private void refresh() {

        synchronized (manager) {
            queued = false;
            if (!plugin.isEnabled()) {
                return;
            }
            if (nativeTree) {
                reregisterRoots();
                return;
            }
            final Method sync = syncCommands;
            if (sync == null) {
                return;
            }
            try {
                final Server server = plugin.getServer();
                sync.invoke(server);
                if (UPDATE_PLAYER_COMMANDS != null) {
                    for (final Player player : server.getOnlinePlayers()) {
                        UPDATE_PLAYER_COMMANDS.invoke(player);
                    }
                }
            } catch (final ReflectiveOperationException failure) {
                plugin.getLogger().log(Level.WARNING, "Could not refresh the legacy Brigadier tree", failure);
            }
        }

    }

    /**
     * Cloud's Paper handler merges late subcommands into the wrapper Paper returns for an existing
     * root, which never reaches the real dispatcher on Paper 1.21+ (ApiMirrorRootNode). Re-register
     * the whole root from the current Cloud tree instead, once per tick for all inserts that
     * {@link SilentCommandInsert} kept from the dispatcher. Cloud updates the players' command trees
     * after each call, so the asynchronous build of the previous one is awaited before the next
     * mutation.
     */
    private void reregisterRoots() {

        final CommandRegistrationHandler<PlatformSender> handler = manager.commandRegistrationHandler();
        for (final String label : labels) {
            Command<PlatformSender> owner = null;
            for (final Command<PlatformSender> command : manager.commands()) {
                if (command.rootComponent().name().equals(label)) {
                    owner = command;
                    break;
                }
            }
            if (owner == null) {
                continue;
            }
            try {
                sendDrain.await();
                handler.unregisterRootCommand(owner.rootComponent());
                silentInsert.forget(label);
                sendDrain.await();
                handler.registerCommand(owner);
            } catch (final RuntimeException failure) {
                plugin.getLogger().log(Level.WARNING, "Could not refresh the Brigadier tree of /" + label, failure);
            }
        }
        labels.clear();

    }

    static boolean hasMirroredDispatcher(final @NotNull Server server) {

        return hasClass(server, "io.papermc.paper.command.brigadier.ApiMirrorRootNode");
    }

    private static @Nullable Method legacySync(
            final @NotNull Server server
    ) {

        if (hasClass(server, "io.papermc.paper.command.brigadier.CommandSourceStack")) {
            return null;
        }
        try {
            return server.getClass().getMethod("syncCommands");
        } catch (final NoSuchMethodException unavailable) {
            return null;
        }

    }

    private static @Nullable Method findMethod(
            final @NotNull Class<?> type,
            final @NotNull String name
    ) {

        try {
            return type.getMethod(name);
        } catch (final NoSuchMethodException ignored) {
            return null;
        }

    }

    private static boolean hasClass(
            final @NotNull Server server,
            final @NotNull String name
    ) {

        try {
            Class.forName(name, false, server.getClass().getClassLoader());
            return true;
        } catch (final ClassNotFoundException ignored) {
            return false;
        }

    }

}
