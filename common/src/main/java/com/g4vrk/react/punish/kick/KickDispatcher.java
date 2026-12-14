package com.g4vrk.react.punish.kick;

import com.g4vrk.react.api.event.bus.EventDispatcher;
import com.g4vrk.react.api.event.punish.KickAnimationEvent;
import com.g4vrk.react.api.platform.PlatformServer;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Serializes kick decisions on the global scheduler. The scene can request completion
 * from any thread. A stale scene cannot disconnect a different login of the same UUID.
 */
public final class KickDispatcher {

    private static final TickSchedule WATCHDOG = TickSchedule.delayed(640);
    private final Map<UUID, Kick> active = new HashMap<>();
    private final PlatformServer server;
    private final TaskScheduler<PlatformPlayer> scheduler;
    private final EventDispatcher events;
    private final Logger logger;

    public KickDispatcher(
            final @NotNull PlatformServer server,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler,
            final @NotNull EventDispatcher events,
            final @NotNull Logger logger
    ) {

        this.server = server;
        this.scheduler = scheduler;
        this.events = events;
        this.logger = logger;

    }

    public void request(
            final @NotNull PlatformPlayer player,
            final @NotNull String reason
    ) {

        final UUID id = player.uniqueId();
        final int entity = player.entityId();
        this.scheduler.schedule(() -> start(id, entity, reason), TickSchedule.instant());

    }

    private void start(
            final @NotNull UUID id,
            final int entity,
            final @NotNull String reason
    ) {

        final PlatformPlayer player = this.server.player(id);
        if (player == null || !player.online() || player.entityId() != entity) {
            return;
        }
        final Kick previous = this.active.get(id);
        if (previous != null) {
            if (previous.entity == entity) {
                return;
            }
            previous.cancelTimer();
        }
        final Kick kick = new Kick(id, entity, reason);
        this.active.put(id, kick);
        try {
            final Consumer<Runnable> animation = this.events.post(new KickAnimationEvent(player, reason)).animation();
            if (animation == null) {
                kick.finish();
                return;
            }
            kick.timeout = this.scheduler.schedule(kick::finish, WATCHDOG);
            animation.accept(kick::complete);
        } catch (final RuntimeException | LinkageError failure) {
            this.logger.warn("Kick animation failed for {}, continuing with the kick", id, failure);
            kick.finish();
        }

    }

    private final class Kick {

        private final UUID id;
        private final int entity;
        private final String reason;
        private Task timeout;

        private Kick(
                final @NotNull UUID id,
                final int entity,
                final @NotNull String reason
        ) {

            this.id = id;
            this.entity = entity;
            this.reason = reason;

        }

        private void complete() {

            scheduler.schedule(this::finish, TickSchedule.instant());

        }

        private void cancelTimer() {

            if (this.timeout != null) {
                this.timeout.cancel();
                this.timeout = null;
            }

        }

        private void finish() {

            if (!active.remove(this.id, this)) {
                return;
            }
            cancelTimer();
            final PlatformPlayer player = server.player(this.id);
            if (player != null && player.online() && player.entityId() == this.entity) {
                final String suffix = this.reason.isBlank() ? "" : " " + this.reason;
                server.dispatchConsoleCommand("kick " + player.name() + suffix);
            }

        }

    }

}
