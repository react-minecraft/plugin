package com.g4vrk.react.extension.scope;

import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies cleanup when a platform rejects submissions or fails to cancel a task.
 */
final class ScopedSchedulerTest {

    @Test
    void rejectedSubmissionCancelsTheWrapperImmediately() {

        final List<Task> submitted = new ArrayList<>();
        final RejectedExecutionException rejection = new RejectedExecutionException();
        try (final ScopedScheduler scheduler = scheduler((source, method, arguments) -> {
            submitted.add((Task) arguments[0]);
            throw rejection;
        })) {
            assertSame(rejection, assertThrows(RejectedExecutionException.class,
                    () -> scheduler.scheduleAsync(submitted::clear, TickSchedule.instant())));
            assertEquals(1, submitted.size());
            assertTrue(submitted.get(0).isCancelled());
        }

    }

    @Test
    void shutdownAttemptsEveryCancellationEvenWhenAllFail() {

        final List<Object> attempts = new ArrayList<>();
        final ScopedScheduler scheduler = scheduler((source, method, arguments) ->
                Proxy.newProxyInstance(Task.class.getClassLoader(), new Class<?>[]{Task.class}, (task, call, args) -> {
                    if (call.getName().equals("cancel")) {
                        attempts.add(task);
                        throw new IllegalStateException();
                    }
                    return false;
                }));
        final Task first = scheduler.schedule(attempts::clear, TickSchedule.repeating(1, 60));
        final Task second = scheduler.scheduleAsync(attempts::clear, TickSchedule.repeating(1, 60));

        final IllegalStateException failure = assertThrows(IllegalStateException.class, scheduler::close);
        assertEquals(1, failure.getSuppressed().length);
        assertEquals(2, attempts.size());
        assertTrue(first.isCancelled());
        assertTrue(second.isCancelled());
        scheduler.close();
        assertEquals(2, attempts.size());

    }

    @SuppressWarnings("unchecked")
    private static @NotNull ScopedScheduler scheduler(
            final @NotNull InvocationHandler handler
    ) {

        final Class<?> type = TaskScheduler.class;
        final TaskScheduler<PlatformPlayer> delegate = (TaskScheduler<PlatformPlayer>) Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[]{type}, handler);
        return new ScopedScheduler(delegate);

    }

}
