package com.g4vrk.react.bukkit.command;

import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.bukkit.sender.BukkitPlatformSender;
import io.leangen.geantyref.TypeToken;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.BlockCommandSender;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.SenderMapper;
import org.incendo.cloud.bukkit.parser.selector.MultiplePlayerSelectorParser;
import org.incendo.cloud.brigadier.BrigadierManagerHolder;
import org.incendo.cloud.execution.ExecutionCoordinator;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.logging.Level;

/**
 * Creates Cloud's lifecycle-based {@code PaperCommandManager} on Paper 1.20.6+ (including Leaf,
 * Folia and Paper 26.x), which registers real Brigadier literals and typed arguments instead of
 * the greedy Bukkit command mirror.
 *
 * <p>Everything Paper-specific is resolved reflectively because this module is compiled against the
 * Spigot 1.16.5 API and must keep loading on Paper 1.16.5.</p>
 */
final class ModernPaperCommandManager {

    private static final String SOURCE_TYPE = "io.papermc.paper.command.brigadier.CommandSourceStack";
    private static final String LIFECYCLE_TYPE = "io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager";
    private static final String MANAGER_TYPE = "org.incendo.cloud.paper.PaperCommandManager";

    private ModernPaperCommandManager() {

    }

    /**
     * Creates the modern manager when the running server supports the Paper Commands API.
     *
     * @param plugin      the owning plugin, must be in its enable phase
     * @param coordinator the execution coordinator
     * @return the manager, or {@code null} when the legacy Bukkit manager must be used
     */
    static @Nullable CommandManager<PlatformSender> create(
            final @NotNull Plugin plugin,
            final @NotNull ExecutionCoordinator<PlatformSender> coordinator
    ) {

        final ClassLoader serverLoader = plugin.getServer().getClass().getClassLoader();
        final Class<?> sourceType;
        try {
            sourceType = Class.forName(SOURCE_TYPE, false, serverLoader);
            Class.forName(LIFECYCLE_TYPE, false, serverLoader);
        } catch (final ClassNotFoundException unavailable) {
            return null;
        }
        try {
            final Class<?> managerType = Class.forName(MANAGER_TYPE, true, ModernPaperCommandManager.class.getClassLoader());
            final Method getSender = sourceType.getMethod("getSender");
            final SenderMapper<Object, PlatformSender> mapper = SenderMapper.create(
                    source -> BukkitPlatformSender.wrap(senderOf(getSender, source)),
                    sender -> source(sourceType, (CommandSender) sender.handle())
            );
            final Object builder = managerType.getMethod("builder", SenderMapper.class).invoke(null, mapper);
            final Object coordinated = builder.getClass()
                    .getMethod("executionCoordinator", ExecutionCoordinator.class)
                    .invoke(builder, coordinator);
            final Object manager = coordinated.getClass()
                    .getMethod("buildOnEnable", Plugin.class)
                    .invoke(coordinated, plugin);
            @SuppressWarnings("unchecked")
            final CommandManager<PlatformSender> typed = (CommandManager<PlatformSender>) manager;
            @SuppressWarnings("unchecked")
            final BrigadierManagerHolder<PlatformSender, ?> holder = (BrigadierManagerHolder<PlatformSender, ?>) manager;
            holder.brigadierManager().setNativeSuggestions(
                    new TypeToken<MultiplePlayerSelectorParser<PlatformSender>>() {},
                    false
            );
            return typed;
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError failure) {
            plugin.getLogger().log(Level.WARNING, "Paper Commands API is unavailable, using the Bukkit command mirror", failure);
            return null;
        }

    }

    private static @NotNull CommandSender senderOf(
            final @NotNull Method getSender,
            final @NotNull Object source
    ) {

        try {
            return (CommandSender) getSender.invoke(source);
        } catch (final IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read the command sender", failure);
        } catch (final InvocationTargetException failure) {
            throw new IllegalStateException("Cannot read the command sender", failure.getCause());
        }

    }

    /**
     * Builds the minimal {@code CommandSourceStack} Cloud needs when it maps a platform sender back
     * to a Paper source (permission checks and the Bukkit sender context key).
     */
    private static @NotNull Object source(
            final @NotNull Class<?> sourceType,
            final @NotNull CommandSender sender
    ) {

        return Proxy.newProxyInstance(sourceType.getClassLoader(), new Class<?>[]{sourceType}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "getSender":
                    return sender;
                case "getExecutor":
                    return sender instanceof Entity ? sender : null;
                case "getLocation":
                    return locationOf(sender);
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return "CommandSourceStack[" + sender.getName() + "]";
                default:
                    throw new UnsupportedOperationException(method.getName());
            }
        });

    }

    private static @NotNull Location locationOf(
            final @NotNull CommandSender sender
    ) {

        if (sender instanceof Entity entity) {
            return entity.getLocation();
        }
        if (sender instanceof BlockCommandSender block) {
            return block.getBlock().getLocation();
        }
        final List<World> worlds = Bukkit.getWorlds();
        return worlds.get(0).getSpawnLocation();

    }

}
