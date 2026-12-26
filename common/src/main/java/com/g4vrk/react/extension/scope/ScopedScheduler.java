package com.g4vrk.react.extension.scope;

import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Pure-Java scoped scheduler wrapper that cancels every task owned by an extension on {@link #close()}.
 */
public final class ScopedScheduler implements TaskScheduler<PlatformPlayer>, AutoCloseable {

    private final TaskScheduler<PlatformPlayer> delegate;
    private final Set<ScopedTask> tasks = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean closed = new AtomicBoolean();

    public ScopedScheduler(
            final @NotNull TaskScheduler<PlatformPlayer> delegate
    ) {

        this.delegate = delegate;

    }

    @Override
    public @NotNull Task schedule(
            final @NotNull Runnable runnable,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(runnable, null, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.schedule(task, schedule));

    }

    @Override
    public @NotNull Task schedule(
            final @NotNull Consumer<Task> consumer,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(null, consumer, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.schedule(task, schedule));

    }

    @Override
    public @NotNull Task scheduleAsync(
            final @NotNull Runnable runnable,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(runnable, null, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.scheduleAsync(task, schedule));

    }

    @Override
    public @NotNull Task scheduleAsync(
            final @NotNull Consumer<Task> consumer,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(null, consumer, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.scheduleAsync(task, schedule));

    }

    @Override
    public @NotNull Task scheduleEntity(
            final @NotNull PlatformPlayer entityHandle,
            final @NotNull Runnable runnable,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(runnable, null, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.scheduleEntity(entityHandle, task, schedule));

    }

    @Override
    public @NotNull Task scheduleEntity(
            final @NotNull PlatformPlayer entityHandle,
            final @NotNull Consumer<Task> consumer,
            final @NotNull TickSchedule schedule
    ) {

        final ScopedTask task = register(new ScopedTask(null, consumer, schedule.isRepeating()));
        return attachOrCancel(task, () -> delegate.scheduleEntity(entityHandle, task, schedule));

    }

    private @NotNull ScopedTask register(
            final @NotNull ScopedTask task
    ) {

        if (closed.get()) {
            throw new IllegalStateException("The extension scheduler is closed");
        }
        tasks.add(task);
        if (closed.get()) {
            tasks.remove(task);
            throw new IllegalStateException("The extension scheduler is closed");
        }
        return task;

    }

    private @NotNull Task attachOrCancel(
            final @NotNull ScopedTask task,
            final @NotNull Supplier<Task> submit
    ) {

        try {
            task.attach(submit.get());
            return task;
        } catch (final RuntimeException | Error failure) {
            try {
                task.cancel();
            } catch (final RuntimeException cleanup) {
                if (cleanup != failure) {
                    failure.addSuppressed(cleanup);
                }
            }
            throw failure;
        }

    }

    @Override
    public void close() {

        if (!closed.compareAndSet(false, true)) {
            return;
        }
        final List<ScopedTask> running = List.copyOf(tasks);
        RuntimeException failure = null;
        for (final ScopedTask task : running) {
            try {
                task.cancel();
            } catch (final RuntimeException ex) {
                if (failure == null) {
                    failure = ex;
                } else if (failure != ex) {
                    failure.addSuppressed(ex);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }

    }

    /**
     * Tracks a submission even when the platform invokes it before returning its task handle.
     */
    private final class ScopedTask implements Task, Consumer<Task> {

        private final @Nullable Runnable runnable;
        private final @Nullable Consumer<Task> consumer;
        private final boolean repeating;
        private volatile @Nullable Task task;
        private volatile boolean cancelled;

        private ScopedTask(
                final @Nullable Runnable runnable,
                final @Nullable Consumer<Task> consumer,
                final boolean repeating
        ) {

            this.runnable = runnable;
            this.consumer = consumer;
            this.repeating = repeating;

        }

        private void attach(
                final @NotNull Task task
        ) {

            this.task = task;
            if (cancelled || closed.get()) {
                cancel();
            } else if (task.isCancelled()) {
                release();
            }

        }

        @Override
        public void accept(
                final @NotNull Task task
        ) {

            attach(task);
            if (isCancelled()) {
                return;
            }
            try {
                if (runnable != null) {
                    runnable.run();
                } else if (consumer != null) {
                    consumer.accept(this);
                }
            } catch (final RuntimeException | Error failure) {
                cancel();
                throw failure;
            } finally {
                if (!repeating) {
                    release();
                }
            }

        }

        @Override
        public void cancel() {

            cancelled = true;
            final Task task = this.task;
            try {
                if (task != null) {
                    task.cancel();
                }
            } finally {
                release();
            }

        }

        @Override
        public boolean isCancelled() {

            final Task task = this.task;
            return cancelled || task != null && task.isCancelled();

        }

        @Override
        public boolean sync() {

            final Task task = this.task;
            return task != null && task.sync();

        }

        private void release() {

            tasks.remove(this);

        }

    }

}
