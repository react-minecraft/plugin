package com.g4vrk.react.update;

import com.g4vrk.react.api.update.UpdatePhase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Verifies the on-demand update control of the update service.
 */
final class UpdateServiceControlTest {

    @Test
    void reportsIdleAndRefusesRequestsUntilTheUpdateThreadRuns(@TempDir final Path directory) {

        try (UpdateService service = new UpdateService(
                directory,
                "en",
                NOPLogger.NOP_LOGGER,
                new UpdateService.Plugin(null, directory.resolve("update"), "react", "2.0.0"),
                () -> null,
                event -> {
                }
        )) {
            assertEquals(new UpdatePhase(UpdatePhase.STATE_IDLE, ""), service.control().phase());
            assertFalse(service.control().request());
        }

    }

}
