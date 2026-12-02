package com.g4vrk.react.command;

import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.rcp.RCPHost;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Objects;

/**
 * Appends active RCP command notices to administrative command outputs.
 *
 * <p>Player-targeted notices are queued through the entity scheduler after command actions so
 * they appear below action-dispatched output rather than ahead of the next tick.</p>
 */
public final class CommandNoticePrinter {

    private final RCPHost host;
    private final TaskScheduler<PlatformPlayer> scheduler;

    public CommandNoticePrinter(
            final @NotNull RCPHost host,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler
    ) {

        this.host = Objects.requireNonNull(host, "host");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");

    }

    /**
     * Sends every active command notice to {@code audience}.
     *
     * @param audience the command recipient
     */
    public void print(
            final @NotNull Audience audience
    ) {

        Objects.requireNonNull(audience, "audience");
        final List<Component> notices = host.commandNotices();
        if (notices.isEmpty()) {
            return;
        }
        if (audience instanceof final PlatformPlayer player) {
            if (player.online()) {
                scheduler.scheduleEntity(player, () -> {
                    if (player.online()) {
                        sendAll(player, notices);
                    }
                }, TickSchedule.instant());
            }
            return;
        }
        sendAll(audience, notices);

    }

    private static void sendAll(
            final @NotNull Audience audience,
            final @NotNull List<Component> notices
    ) {

        for (int i = 0, count = notices.size(); i < count; i++) {
            audience.sendMessage(notices.get(i));
        }

    }

}
