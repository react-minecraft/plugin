package com.g4vrk.react.command.argument.impl;

import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.functionalActions.parser.impl.SimpleActionParser;
import com.g4vrk.functionalActions.registry.ActionRegistry;
import com.g4vrk.functionalActions.registry.impl.SimpleActionRegistry;
import com.g4vrk.react.config.ConfigManager;
import com.g4vrk.react.config.model.ActionsConfig;
import net.kyori.adventure.audience.Audience;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the duration text of {@code /react bypass} with the bundled unit suffixes of {@code actions.yml}.
 *
 * <p>{@link BypassArgument#format(Duration)} is private, so the tests call it reflectively.</p>
 */
class BypassArgumentFormatTest {

    @Test
    void formatsRussianUnitsAndSkipsZeroParts(@TempDir final Path directory) throws Exception {

        final ActionsConfig actions = load(directory, "ru");

        assertEquals("1д 1ч 1м 1с", format(actions, Duration.ofSeconds(90_061L)));
        assertEquals("23ч 59м 59с", format(actions, Duration.ofSeconds(86_399L)));
        assertEquals("2д 5с", format(actions, Duration.ofSeconds(172_805L)));
        assertEquals("0с", format(actions, Duration.ZERO));

    }

    @Test
    void formatsEnglishUnitsAndSkipsZeroParts(@TempDir final Path directory) throws Exception {

        final ActionsConfig actions = load(directory, "en");

        assertEquals("1d 1h 1m 1s", format(actions, Duration.ofSeconds(90_061L)));
        assertEquals("23h 59m 59s", format(actions, Duration.ofSeconds(86_399L)));
        assertEquals("2d 5s", format(actions, Duration.ofSeconds(172_805L)));
        assertEquals("1h", format(actions, Duration.ofHours(1L)));

    }

    @Test
    void formatsNegativeAndSubSecondDurationsAsZeroSeconds(@TempDir final Path directory) throws Exception {

        final ActionsConfig actions = load(directory, "en");

        assertEquals("0s", format(actions, Duration.ofSeconds(-5L)));
        assertEquals("0s", format(actions, Duration.ofMillis(999L)));

    }

    private static ActionsConfig load(
            final Path directory,
            final String language
    ) throws Exception {

        final ConfigManager configs = new ConfigManager(directory, language, NOPLogger.NOP_LOGGER);
        configs.load();
        return configs.actions();

    }

    private static String format(
            final ActionsConfig actions,
            final Duration duration
    ) throws Exception {

        final ActionRegistry<Audience> registry = new SimpleActionRegistry<>();
        final ActionParser<Audience> parser = new SimpleActionParser<>(registry);
        final BypassArgument argument = new BypassArgument(null, null, parser, actions, null);
        final Method method = BypassArgument.class.getDeclaredMethod("format", Duration.class);
        method.setAccessible(true);
        return (String) method.invoke(argument, duration);

    }

}
