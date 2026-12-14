package com.g4vrk.react.bukkit.command;

import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Waits until Paper's asynchronous command tree builders are idle.
 *
 * <p>Paper builds the packet of {@code Player#updateCommands()} on the "Paper Async Command Builder
 * Thread Pool" (a fixed two-thread {@code Commands.COMMAND_SENDING_POOL}) and reads the live
 * Brigadier dispatcher there without any lock, only the direct children of the root are copied on
 * the calling thread. Cloud's Paper handler calls {@code updateCommands()} after each root it
 * registers or unregisters, so a following mutation of the dispatcher races with the build of the
 * previous one and fails with a {@code ConcurrentModificationException}. Calling
 * {@link #await()} on the main thread before every mutation closes that window, because only the
 * main thread starts new builds.</p>
 */
final class CommandSendDrain {

    private static final String COMMANDS_TYPE = "net.minecraft.commands.Commands";
    private static final String POOL_FIELD = "COMMAND_SENDING_POOL";
    private static final long TIMEOUT_MILLIS = 2000L;

    private final @Nullable ThreadPoolExecutor pool;
    private final Logger logger;
    private boolean broken;

    CommandSendDrain(
            final @Nullable ThreadPoolExecutor pool,
            final @NotNull Logger logger
    ) {

        this.pool = pool;
        this.logger = logger;

    }

    /**
     * Resolves Paper's command sending pool once.
     *
     * @param plugin     the owning plugin
     * @param nativeTree whether the server uses the native Brigadier tree
     * @return the drain, which does nothing when the pool is unavailable
     */
    static @NotNull CommandSendDrain create(
            final @NotNull Plugin plugin,
            final boolean nativeTree
    ) {

        final Logger logger = plugin.getLogger();
        if (!nativeTree) {
            return new CommandSendDrain(null, logger);
        }
        try {
            final Class<?> commands = Class.forName(COMMANDS_TYPE, false, plugin.getServer().getClass().getClassLoader());
            final Object pool = commands.getField(POOL_FIELD).get(null);
            if (pool instanceof ThreadPoolExecutor executor) {
                return new CommandSendDrain(executor, logger);
            }
            logger.warning("Paper's command sending pool is " + pool + ", command tree reloads may race with client updates");
        } catch (final ReflectiveOperationException | RuntimeException | LinkageError failure) {
            logger.log(Level.WARNING, "Could not resolve Paper's command sending pool, command tree reloads may race with client updates", failure);
        }
        return new CommandSendDrain(null, logger);

    }

    /**
     * Blocks until every command tree build queued so far has finished.
     *
     * <p>One barrier task is queued per pool thread behind the pending builds, so the barrier only
     * trips once all earlier builds are done. Must be called from the thread that starts builds.</p>
     */
    void await() {

        final ThreadPoolExecutor executor = pool;
        if (executor == null || broken || executor.isShutdown()) {
            return;
        }
        final int threads = Math.max(1, executor.getCorePoolSize());
        final CyclicBarrier barrier = new CyclicBarrier(threads + 1);
        try {
            for (int index = 0; index < threads; index++) {
                executor.execute(() -> arrive(barrier));
            }
            barrier.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (final BrokenBarrierException | TimeoutException | RejectedExecutionException failure) {
            broken = true;
            logger.log(Level.WARNING, "Paper's command sending pool did not become idle, command tree reloads may race with client updates", failure);
        }

    }

    private static void arrive(
            final @NotNull CyclicBarrier barrier
    ) {

        try {
            barrier.await(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (final BrokenBarrierException | TimeoutException ignored) {
            /*
             * The waiting side reports the failure.
             */
        }

    }

}
