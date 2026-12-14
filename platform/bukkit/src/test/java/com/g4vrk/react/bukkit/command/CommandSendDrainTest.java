package com.g4vrk.react.bukkit.command;

import org.junit.jupiter.api.Test;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Checks that the drain returns only after every queued command tree build has finished.
 */
final class CommandSendDrainTest {

    @Test
    void awaitWaitsForQueuedBuilds() {

        final ThreadPoolExecutor pool = new ThreadPoolExecutor(2, 2, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
        final AtomicInteger finished = new AtomicInteger();
        try {
            for (int index = 0; index < 6; index++) {
                pool.execute(() -> {
                    try {
                        Thread.sleep(40L);
                    } catch (final InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    finished.incrementAndGet();
                });
            }
            new CommandSendDrain(pool, Logger.getAnonymousLogger()).await();
            assertEquals(6, finished.get());
        } finally {
            pool.shutdownNow();
        }

    }

}
