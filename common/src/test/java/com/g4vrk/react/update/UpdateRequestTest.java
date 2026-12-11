package com.g4vrk.react.update;

import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import com.g4vrk.react.extension.descriptor.ExtensionKind;
import com.g4vrk.react.update.component.UpdateTargetScanner.TargetComponent;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the guard behind {@code /react update} and the choice of the components it checks.
 */
final class UpdateRequestTest {

    @Test
    void refusesASecondTaskWhileOneRuns() throws Exception {

        final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
        try {
            final UpdateRequest request = new UpdateRequest(
                    () -> executor,
                    () -> false,
                    () -> {
                    },
                    NOPLogger.NOP_LOGGER,
                    List::of,
                    Map.of()
            );
            final CountDownLatch started = new CountDownLatch(1);
            final CountDownLatch release = new CountDownLatch(1);
            final AtomicInteger ran = new AtomicInteger();

            assertTrue(request.submit(() -> {
                started.countDown();
                await(release);
                ran.incrementAndGet();
            }));
            assertTrue(started.await(5, TimeUnit.SECONDS));
            assertFalse(request.submit(ran::incrementAndGet));
            assertFalse(request.request());

            release.countDown();
            final CountDownLatch next = new CountDownLatch(1);
            boolean accepted = false;
            for (int attempt = 0; attempt < 500 && !accepted; attempt++) {
                accepted = request.submit(next::countDown);
                if (!accepted) {
                    Thread.sleep(10L);
                }
            }
            assertTrue(accepted);
            assertTrue(next.await(5, TimeUnit.SECONDS));
            assertEquals(1, ran.get());
        } finally {
            executor.shutdownNow();
        }

    }

    @Test
    void selectsThePluginAnExtensionByNameOrEverything() {

        final TargetComponent plugin = component(UpdateDownloadedEvent.Kind.PLUGIN, "React", null);
        final TargetComponent rcp = component(UpdateDownloadedEvent.Kind.RCP, "React", ExtensionKind.RCP);
        final TargetComponent addon = component(UpdateDownloadedEvent.Kind.ADDON, "Shop", ExtensionKind.ADDON);

        assertTrue(UpdateSelection.selected(plugin, null));
        assertTrue(UpdateSelection.selected(addon, null));

        assertTrue(UpdateSelection.selected(plugin, "plugin"));
        assertTrue(UpdateSelection.selected(plugin, "PLUGIN"));
        assertFalse(UpdateSelection.selected(rcp, "plugin"));
        assertFalse(UpdateSelection.selected(addon, "plugin"));

        assertTrue(UpdateSelection.selected(rcp, "react"));
        assertFalse(UpdateSelection.selected(plugin, "React"));
        assertTrue(UpdateSelection.selected(addon, "shop"));
        assertFalse(UpdateSelection.selected(addon, "Maps"));

    }

    private static TargetComponent component(
            final UpdateDownloadedEvent.Kind kind,
            final String name,
            final ExtensionKind extension
    ) {

        return new TargetComponent(
                kind,
                name,
                "react-minecraft/" + name.toLowerCase(),
                name.toLowerCase(),
                Path.of("current.jar"),
                Path.of("target"),
                extension,
                "2.0.2"
        );

    }

    private static void await(
            final CountDownLatch latch
    ) {

        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (final InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }

    }

}
