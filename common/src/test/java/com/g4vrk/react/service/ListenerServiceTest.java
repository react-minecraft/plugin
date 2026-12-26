package com.g4vrk.react.service;

import com.g4vrk.react.React;
import com.g4vrk.react.api.channel.registry.BuiltinChannelRegistry;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.config.ConfigManager;
import com.g4vrk.react.platform.ReactPlatform;
import com.g4vrk.react.platform.listener.PlatformListenerBridge;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.react.player.factory.PlayerFactory;
import com.g4vrk.react.player.registry.PlayerRegistry;
import com.g4vrk.react.rcp.RCPHost;
import com.g4vrk.react.storage.StorageManager;
import com.g4vrk.react.storage.config.factory.DatabaseSettingsFactory;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Isolated;
import org.slf4j.helpers.NOPLogger;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises player replacement and disconnects with the real registry and disabled storage.
 */
@Isolated
final class ListenerServiceTest {

    @Test
    void shutdownReleasesTheStartupMonitorBeforeClosingServices() throws Exception {

        final Constructor<React> constructor = React.class.getDeclaredConstructor();
        constructor.setAccessible(true);
        final React react = constructor.newInstance();
        final List<Boolean> locks = new ArrayList<>();
        final PlatformListenerBridge bridge = proxy(PlatformListenerBridge.class, (source, method, args) -> {
            if (method.getName().equals("unregisterCore")) {
                assertTrue(react.terminated());
                locks.add(Thread.holdsLock(react));
            }
            return null;
        });
        final ReactPlatform platform = proxy(ReactPlatform.class, (source, method, args) -> null);
        field("listeners").set(react, new ListenerService(platform, bridge, NOPLogger.NOP_LOGGER));

        react.terminate();
        react.terminate();
        assertEquals(List.of(false), locks);

    }

    @Test
    void lateTaskCannotReplaceTheNewSessionTaskAndFailedCancellationDoesNotAbortQuit(
            final @TempDir @NotNull Path directory
    ) throws Exception {

        final ConfigManager configs = new ConfigManager(directory, "en", NOPLogger.NOP_LOGGER);
        configs.load();
        configs.database().node("enabled").set(false);
        final StorageManager storage = new StorageManager(NOPLogger.NOP_LOGGER,
                new DatabaseSettingsFactory().create(configs.database(), configs.databaseType(), directory.toFile()));
        final ReactPlatform platform = proxy(ReactPlatform.class, (source, method, args) ->
                method.getName().equals("onlinePlayers") ? List.of() : null);
        final PlatformListenerBridge bridge = proxy(PlatformListenerBridge.class, (source, method, args) -> null);
        final ListenerService listeners = new ListenerService(platform, bridge, NOPLogger.NOP_LOGGER);
        final PlayerRegistry players = new PlayerRegistry();
        final UUID id = UUID.randomUUID();
        final PlatformPlayer first = player(id);
        final PlatformPlayer second = player(id);
        final List<PlatformPlayer> cancelled = new ArrayList<>();
        final List<PlatformPlayer> joined = new ArrayList<>();
        final List<TrackedPlayerImpl> sessions = new ArrayList<>();
        final Object scheduler = proxy(TaskScheduler.class, (source, method, args) -> {
            final PlatformPlayer owner = (PlatformPlayer) args[0];
            sessions.add(players.get(id));
            if (owner == first) {
                listeners.onJoin(second);
            }
            return proxy(Task.class, (task, call, arguments) -> {
                if (call.getName().equals("cancel")) {
                    cancelled.add(owner);
                    throw new IllegalStateException();
                }
                return false;
            });
        });

        final Field configField = field("configs");
        final Field storageField = field("storageManager");
        final Field schedulerField = field("scheduler");
        final React react = React.INSTANCE;
        final Object oldConfigs = react.configs();
        final Object oldStorage = react.storageManager();
        final Object oldScheduler = react.scheduler();
        try {
            configField.set(react, configs);
            storageField.set(react, storage);
            schedulerField.set(react, scheduler);
            listeners.register(configs, players, new PlayerFactory(uuid -> false), storage, new RCPHost(players), joined::add);
            listeners.onJoin(first);
            assertEquals(1, joined.size());
            assertSame(second, joined.get(0));
            assertEquals(1, cancelled.size());
            assertSame(first, cancelled.get(0));
            assertFalse(players.unregisterIfCurrent(sessions.get(0)));
            final TrackedPlayerImpl current = players.get(id);
            assertNotNull(current);
            assertSame(second, current.platform());
            assertTrue(BuiltinChannelRegistry.ALERTS.recipients().contains(second));

            listeners.onQuit(second);
            assertEquals(2, cancelled.size());
            assertSame(second, cancelled.get(1));
            assertNull(players.get(id));
            assertFalse(current.online());
            assertFalse(current.isInferenceCurrent(current.inferenceGeneration()));
            assertFalse(BuiltinChannelRegistry.ALERTS.recipients().contains(second));
        } finally {
            schedulerField.set(react, oldScheduler);
            storageField.set(react, oldStorage);
            configField.set(react, oldConfigs);
            listeners.close();
            storage.close(List.of());
        }

    }

    private static @NotNull Field field(
            final @NotNull String name
    ) throws NoSuchFieldException {

        final Field field = React.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;

    }

    private static @NotNull PlatformPlayer player(
            final @NotNull UUID id
    ) {

        return proxy(PlatformPlayer.class, (source, method, args) -> switch (method.getName()) {
            case "uniqueId" -> id;
            case "name" -> "Orion";
            case "hasPermission", "online" -> true;
            case "hashCode" -> id.hashCode();
            case "equals" -> args[0] instanceof final PlatformPlayer other && id.equals(other.uniqueId());
            default -> throw new AssertionError(method);
        });

    }

    private static <T> @NotNull T proxy(
            final @NotNull Class<T> type,
            final @NotNull InvocationHandler handler
    ) {

        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));

    }

}
