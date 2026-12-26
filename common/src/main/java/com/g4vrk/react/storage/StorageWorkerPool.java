package com.g4vrk.react.storage;

import com.g4vrk.react.storage.config.DatabaseConfig;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class StorageWorkerPool {

    private final ThreadPoolExecutor executor;

    StorageWorkerPool(
            final @NotNull DatabaseConfig settings,
            final @NotNull ThreadFactory threadFactory
    ) {

        this.executor = new ThreadPoolExecutor(
                settings.executorThreads(),
                settings.executorThreads(),
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(settings.executorQueueCapacity()),
                threadFactory,
                new ThreadPoolExecutor.AbortPolicy()
        );

    }

    void execute(
            final @NotNull Runnable action
    ) {

        executor.execute(action);

    }

    @NotNull CompletableFuture<Void> runAsync(
            final @NotNull CheckedRunnable action
    ) {

        return supplyAsync(() -> {
            action.run();
            return null;
        });

    }

    <T> @NotNull CompletableFuture<T> supplyAsync(
            final @NotNull Callable<T> supplier
    ) {

        final CompletableFuture<T> future = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try {
                    future.complete(supplier.call());
                } catch (final Throwable throwable) {
                    future.completeExceptionally(throwable);
                }
            });
        } catch (final RejectedExecutionException ex) {
            future.completeExceptionally(ex);
        }
        return future;

    }

    boolean isShutdown() {

        return executor.isShutdown();

    }

    void shutdown(
            final @NotNull Duration timeout
    ) {

        executor.shutdown();
        try {
            if (!executor.awaitTermination(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                executor.shutdownNow();
            }
        } catch (final InterruptedException ex) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }

    }

    @FunctionalInterface
    interface CheckedRunnable {

        void run() throws Exception;

    }

}
