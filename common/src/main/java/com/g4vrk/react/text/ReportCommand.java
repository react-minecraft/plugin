package com.g4vrk.react.text;

import net.kyori.adventure.text.event.ClickEvent;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;

/**
 * Reads a command while compiling a report template. Adventure 4 stores a string
 * directly, while Adventure 5 exposes it through a typed payload. No reflective
 * lookup or invocation is performed when an already compiled alert is delivered.
 */
final class ReportCommand {

    private static final Method DIRECT = method(ClickEvent.class, "value");
    private static final Method PAYLOAD = DIRECT == null ? method(ClickEvent.class, "payload") : null;
    private static final Method TEXT = textValue();

    private ReportCommand() {

    }

    static @Nullable String read(
            final @Nullable ClickEvent event
    ) {

        if (event == null || !"run_command".equalsIgnoreCase(event.action().name())) {
            return null;
        }
        try {
            if (DIRECT != null) {
                return (String) DIRECT.invoke(event);
            }
            if (PAYLOAD != null && TEXT != null) {
                return (String) TEXT.invoke(PAYLOAD.invoke(event));
            }
        } catch (final ReflectiveOperationException | IllegalArgumentException unavailable) {
            return null;
        }
        return null;

    }

    private static @Nullable Method textValue() {

        if (PAYLOAD == null) {
            return null;
        }
        try {
            final Class<?> text = Class.forName(ClickEvent.class.getName() + "$Payload$Text", false, ClickEvent.class.getClassLoader());
            return method(text, "value");
        } catch (final ClassNotFoundException unavailable) {
            return null;
        }

    }

    private static @Nullable Method method(
            final Class<?> type,
            final String name
    ) {

        try {
            return type.getMethod(name);
        } catch (final NoSuchMethodException unavailable) {
            return null;
        }

    }

}
