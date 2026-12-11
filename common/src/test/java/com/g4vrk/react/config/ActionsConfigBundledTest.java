package com.g4vrk.react.config;

import com.g4vrk.react.config.model.ActionsConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Verifies that the bundled English and Russian {@code actions.yml} load every field added for
 * {@code /react test}, {@code /react bypass}, player plurals, duration units and RCP statuses.
 */
class ActionsConfigBundledTest {

    @Test
    void bundledEnglishActionsFillNewFields(@TempDir final Path directory) throws Exception {

        assertNewFieldsFilled(load(directory, "en"));

    }

    @Test
    void bundledRussianActionsFillNewFields(@TempDir final Path directory) throws Exception {

        assertNewFieldsFilled(load(directory, "ru"));

    }

    private static ActionsConfig load(
            final Path directory,
            final String language
    ) throws Exception {

        final ConfigManager configs = new ConfigManager(directory, language, NOPLogger.NOP_LOGGER);
        configs.load();
        return configs.actions();

    }

    private static void assertNewFieldsFilled(
            final ActionsConfig actions
    ) {

        assertNotNull(actions.test(), "test");
        assertFalse(actions.test().usage().isEmpty(), "test.usage");
        assertFalse(actions.test().alertSent().isEmpty(), "test.alert-sent");
        assertFalse(actions.test().inference().isEmpty(), "test.inference");
        assertFalse(actions.test().noPlayer().isEmpty(), "test.no-player");
        assertText(actions.test().flagged(), "test.flagged");
        assertText(actions.test().clean(), "test.clean");

        assertNotNull(actions.bypass(), "bypass");
        assertFalse(actions.bypass().usage().isEmpty(), "bypass.usage");
        assertText(actions.bypass().allChecks(), "bypass.all-checks");
        assertText(actions.bypass().forever(), "bypass.forever");

        assertNotNull(actions.rcps(), "rcps");
        assertText(actions.rcps().statusUnreachable(), "rcps.status-unreachable");

        assertNotNull(actions.update(), "update");
        assertFalse(actions.update().busy().isEmpty(), "update.busy");
        assertFalse(actions.update().unknown().isEmpty(), "update.unknown");
        assertFalse(actions.update().allCurrent().isEmpty(), "update.all-current");
        assertFalse(actions.update().current().isEmpty(), "update.current");
        assertFalse(actions.update().downloadedPlugin().isEmpty(), "update.downloaded-plugin");
        assertFalse(actions.update().downloadedExtension().isEmpty(), "update.downloaded-extension");
        assertFalse(actions.update().rebooted().isEmpty(), "update.rebooted");
        assertFalse(actions.update().rebootFailed().isEmpty(), "update.reboot-failed");
        assertFalse(actions.update().failed().isEmpty(), "update.failed");

        assertNotNull(actions.texts(), "texts");
        assertText(actions.texts().allChecks(), "texts.all-checks");
        assertText(actions.texts().unitDay(), "texts.unit-day");
        assertText(actions.texts().unitHour(), "texts.unit-hour");
        assertText(actions.texts().unitMinute(), "texts.unit-minute");
        assertText(actions.texts().unitSecond(), "texts.unit-second");
        assertText(actions.texts().playersOne(), "texts.players-one");
        assertText(actions.texts().playersFew(), "texts.players-few");
        assertText(actions.texts().playersMany(), "texts.players-many");

    }

    private static void assertText(
            final String value,
            final String key
    ) {

        assertNotNull(value, key);
        assertFalse(value.isBlank(), key);

    }

}
