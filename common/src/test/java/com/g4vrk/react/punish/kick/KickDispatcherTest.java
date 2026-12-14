package com.g4vrk.react.punish.kick;

import com.g4vrk.react.api.event.punish.KickAnimationEvent;
import com.g4vrk.react.api.platform.PlatformServer;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.config.migration.ReactConfigMigration;
import com.g4vrk.react.event.SimpleEventDispatcher;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;
import org.spongepowered.configurate.BasicConfigurationNode;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class KickDispatcherTest {

    private final UUID uuid = UUID.randomUUID();
    private final List<String> commands = new ArrayList<>();
    private final ArrayDeque<Runnable> ticks = new ArrayDeque<>();
    private final ArrayDeque<Runnable> timers = new ArrayDeque<>();
    private final SimpleEventDispatcher events = new SimpleEventDispatcher(NOPLogger.NOP_LOGGER);
    private PlatformPlayer player = player(43);

    private final PlatformServer server = proxy(PlatformServer.class, (source, method, arguments) -> switch (method.getName()) {
        case "player" -> this.player;
        case "dispatchConsoleCommand" -> this.commands.add((String) arguments[0]);
        default -> throw new AssertionError(method);
    });

    @SuppressWarnings("unchecked")
    private final TaskScheduler<PlatformPlayer> scheduler = proxy(TaskScheduler.class, (source, method, arguments) -> {
        final Runnable runnable = (Runnable) arguments[0];
        final TickSchedule schedule = (TickSchedule) arguments[1];
        final ArrayDeque<Runnable> queue = schedule.getDelay() > 1 ? this.timers : this.ticks;
        queue.add(runnable);
        return proxy(Task.class, (task, called, args) -> {
            if (called.getName().equals("cancel")) {
                queue.remove(runnable);
            }
            return null;
        });
    });

    private final KickDispatcher dispatcher = new KickDispatcher(this.server, this.scheduler, this.events, NOPLogger.NOP_LOGGER);

    @Test
    void noProviderAndFailedProviderUseOrdinaryKick() {

        this.dispatcher.request(this.player, "one");
        drain();
        this.events.subscribe(KickAnimationEvent.class, offer -> offer.offer(finish -> {
            throw new IllegalStateException("bad animation");
        }));
        this.dispatcher.request(this.player, "two");
        drain();
        assertEquals(List.of("kick Orion one", "kick Orion two"), this.commands);
        assertTrue(this.timers.isEmpty());

    }

    @Test
    void reservesOneSceneAndOneKickPerLogin() {

        final AtomicReference<Runnable> impact = new AtomicReference<>();
        final List<String> started = new ArrayList<>();
        this.events.subscribe(KickAnimationEvent.class, event -> {
            assertTrue(event.offer(finish -> {
                impact.set(finish);
                started.add(event.reason());
            }));
            assertFalse(event.offer(Runnable::run));
        });
        this.dispatcher.request(this.player, "first");
        this.dispatcher.request(this.player, "duplicate");
        drain();
        assertEquals(List.of("first"), started);
        assertTrue(this.commands.isEmpty());
        impact.get().run();
        impact.get().run();
        drain();
        assertEquals(List.of("kick Orion first"), this.commands);
        assertTrue(this.timers.isEmpty());

    }

    @Test
    void staleCompletionCannotKickANewLoginAndTimeoutCannotDoubleKick() {

        final AtomicReference<Runnable> impact = new AtomicReference<>();
        this.events.subscribe(KickAnimationEvent.class, event -> event.offer(impact::set));
        this.dispatcher.request(this.player, "old");
        drain();
        final Runnable old = impact.get();
        this.player = player(55);
        this.dispatcher.request(this.player, "new");
        drain();
        old.run();
        drain();
        assertTrue(this.commands.isEmpty());
        assertEquals(1, this.timers.size());
        this.timers.remove().run();
        impact.get().run();
        drain();
        assertEquals(List.of("kick Orion new"), this.commands);

    }

    @Test
    void migratesOnlyTheSingleStockKick() throws Exception {

        final String stock = "[console] kick <player> [React] Heuristic violations (Aim-AI)";
        final var root = BasicConfigurationNode.root();
        final var actions = root.node("punishments", "aim", "every", "10;8");
        for (final List<String> input : List.of(List.of(stock, "[reset-vl]"), List.of("[console] kick <player> custom"), List.of(stock))) {
            root.node("config-version").set(3);
            actions.set(input);
            ReactConfigMigration.punishments().apply(root);
            assertEquals(input.equals(List.of(stock)) ? List.of("[kick] [React] Heuristic violations (Aim-AI)") : input,
                    actions.getList(String.class));
            assertEquals(4, root.node("config-version").getInt());
        }

    }

    private void drain() {

        while (!this.ticks.isEmpty()) {
            this.ticks.remove().run();
        }

    }

    private PlatformPlayer player(
            final int entityId
    ) {

        return proxy(PlatformPlayer.class, (source, method, arguments) -> switch (method.getName()) {
            case "name" -> "Orion";
            case "uniqueId" -> this.uuid;
            case "entityId" -> entityId;
            case "online" -> true;
            default -> throw new AssertionError(method);
        });

    }

    private static <T> T proxy(
            final Class<T> type,
            final InvocationHandler handler
    ) {

        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));

    }

}
