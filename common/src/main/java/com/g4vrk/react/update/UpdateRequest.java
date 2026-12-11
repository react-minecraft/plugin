package com.g4vrk.react.update;

import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import com.g4vrk.react.api.update.UpdateControl;
import com.g4vrk.react.api.update.UpdatePhase;
import com.g4vrk.react.update.UpdateService.UpdateState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Runs one update check on the update thread when asked, and tells where the updates stand.
 */
final class UpdateRequest implements UpdateControl {

    private final Supplier<@Nullable ScheduledExecutorService> timer;
    private final BooleanSupplier closed;
    private final Runnable check;
    private final Logger logger;
    private final Supplier<Collection<UpdateDownloadedEvent>> pending;
    private final Map<String, UpdateState> statuses;
    private final AtomicBoolean running = new AtomicBoolean();

    UpdateRequest(
            final @NotNull Supplier<@Nullable ScheduledExecutorService> timer,
            final @NotNull BooleanSupplier closed,
            final @NotNull Runnable check,
            final @NotNull Logger logger,
            final @NotNull Supplier<Collection<UpdateDownloadedEvent>> pending,
            final @NotNull Map<String, UpdateState> statuses
    ) {

        this.timer = timer;
        this.closed = closed;
        this.check = check;
        this.logger = logger;
        this.pending = pending;
        this.statuses = statuses;

    }

    /**
     * Queues one check of everything unless one asked for by an earlier call is still queued or running.
     * It stages jars like the periodic check and never reboots an extension.
     */
    @Override
    public boolean request() {

        return submit(check);

    }

    /**
     * Queues a task on the update thread unless a requested check is still queued or running.
     *
     * @param task the task
     * @return {@code false} when it was refused
     */
    boolean submit(
            final @NotNull Runnable task
    ) {

        final ScheduledExecutorService executor = timer.get();
        if (closed.getAsBoolean() || executor == null || !running.compareAndSet(false, true)) {
            return false;
        }
        try {
            executor.execute(() -> run(task));
            return true;
        } catch (final RejectedExecutionException closing) {
            running.set(false);
            return false;
        }

    }

    /**
     * Queues a task like {@link #submit(Runnable)} and hands out what it returns.
     *
     * @param task the task
     * @param <T>  what the task returns
     * @return the result once the task ran, or empty when it was refused
     */
    <T> @NotNull Optional<CompletableFuture<T>> call(
            final @NotNull Supplier<T> task
    ) {

        final CompletableFuture<T> result = new CompletableFuture<>();
        final boolean accepted = submit(() -> {
            try {
                result.complete(task.get());
            } catch (final RuntimeException failure) {
                result.completeExceptionally(failure);
                throw failure;
            }
        });
        return accepted ? Optional.of(result) : Optional.empty();

    }

    private void run(
            final @NotNull Runnable task
    ) {

        try {
            task.run();
        } catch (final RuntimeException failure) {
            logger.error("Could not check for updates", failure);
        } finally {
            running.set(false);
        }

    }

    /**
     * Summarises the staged jars and the last result of every repository: {@code downloading} while a
     * requested check runs, then {@code staged}, {@code failed}, {@code disabled} or {@code idle}.
     */
    @Override
    public @NotNull UpdatePhase phase() {

        if (running.get()) {
            return new UpdatePhase(UpdatePhase.STATE_DOWNLOADING, "");
        }
        final StringJoiner staged = new StringJoiner(", ");
        for (final UpdateDownloadedEvent event : pending.get()) {
            staged.add(switch (event.kind()) {
                case PLUGIN -> "plugin " + event.version();
                case RCP -> "RCP " + event.version();
                case ADDON -> event.name() + " " + event.version();
            });
        }
        if (staged.length() > 0) {
            return new UpdatePhase(UpdatePhase.STATE_STAGED, staged.toString());
        }
        final StringJoiner failed = new StringJoiner(", ");
        boolean disabled = !statuses.isEmpty();
        for (final Map.Entry<String, UpdateState> entry : statuses.entrySet()) {
            final String state = entry.getValue().state();
            disabled &= state.equals("disabled");
            if (state.equals("offline") || state.equals("rejected") || state.equals("failed")
                    || state.equals("no jar") || state.startsWith("needs api-version")) {
                failed.add(entry.getKey().substring(entry.getKey().indexOf('/') + 1) + ": " + state);
            }
        }
        if (failed.length() > 0) {
            return new UpdatePhase(UpdatePhase.STATE_FAILED, failed.toString());
        }
        return new UpdatePhase(disabled ? UpdatePhase.STATE_DISABLED : UpdatePhase.STATE_IDLE, "");

    }

}
