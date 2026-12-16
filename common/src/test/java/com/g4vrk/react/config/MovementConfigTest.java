package com.g4vrk.react.config;

import com.g4vrk.react.check.impl.movement.MovementSimulation;
import com.g4vrk.react.check.impl.movement.MovementTimer;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.config.model.MovementConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the two observation targets and verifies that reload preserves local debug actions.
 */
final class MovementConfigTest {

    @Test
    void movementChecksHaveIndependentPolicies(final @TempDir Path directory) throws Exception {

        for (final String language : List.of("en", "ru")) {
            final Path root = directory.resolve(language);
            final ConfigManager configs = new ConfigManager(root, language, NOPLogger.NOP_LOGGER);
            configs.load();
            for (final Class<?> type : List.of(MovementTimer.class, MovementSimulation.class)) {
                final CheckInfo info = type.getAnnotation(CheckInfo.class);
                assertTrue(info.experimental());
                assertTrue(configs.check(info.configId()) instanceof MovementConfig);
                assertTrue(configs.checks().get(info.configId()).debug().get(0).contains("<details>"));
            }
            Files.writeString(root.resolve("checks/movement-timer.yml"), "debug: [custom]\nconfig-version: 1\n");
            configs.load();
            assertEquals(List.of("custom"), configs.checks().get("movement-timer").debug());
            assertTrue(configs.checks().containsKey("aim-ai"));
            assertTrue(configs.checks().get("movement-simulation").debug().get(0).contains("<check>"));
        }

    }

}
