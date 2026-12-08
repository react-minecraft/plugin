package com.g4vrk.react.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Turns a report's {@code <details>} text into an Adventure {@link Component} without calling
 * MiniMessage for plain text or the single-color {@code <color:#RRGGBB>...</color>} format.
 */
final class PreparedDetailsParser {

    private static final String COLOR_PREFIX = "<color:#";
    private static final String COLOR_SUFFIX = "</color>";

    private PreparedDetailsParser() {

    }

    static @NotNull Component render(
            final @NotNull String details,
            final @NotNull Style baseStyle,
            final @NotNull Function<String, Component> parser
    ) {

        if (details.isEmpty()) {
            return Component.empty();
        }

        final Component colored = tryFastHexColor(details, baseStyle);

        if (colored != null) {
            return colored;
        }

        if (isPlainText(details)) {
            return Component.text(details, baseStyle);
        }

        final Component parsed = parser.apply(details);
        return baseStyle.isEmpty() ? parsed : Component.text().style(baseStyle).append(parsed).build();

    }

    private static @Nullable Component tryFastHexColor(
            final @NotNull String details,
            final @NotNull Style baseStyle
    ) {

        final int length = details.length();

        if (length < COLOR_PREFIX.length() + 7 + COLOR_SUFFIX.length()
                || !details.startsWith(COLOR_PREFIX)
                || details.charAt(14) != '>'
                || !details.endsWith(COLOR_SUFFIX)) {
            return null;
        }

        final int rgb = parseHexRgb(details, 8);

        if (rgb < 0) {
            return null;
        }

        final int bodyStart = 15;
        final int bodyEnd = length - COLOR_SUFFIX.length();
        StringBuilder unescaped = null;

        for (int index = bodyStart; index < bodyEnd; index++) {
            final char current = details.charAt(index);

            if (current == '\\' && index + 1 < bodyEnd && details.charAt(index + 1) == '<') {
                if (unescaped == null) {
                    unescaped = new StringBuilder(bodyEnd - bodyStart);
                    unescaped.append(details, bodyStart, index);
                }
                unescaped.append('<');
                index++;
                continue;
            }

            if (current == '<' || current == '&' || current == '\u00A7') {
                return null;
            }

            if (unescaped != null) {
                unescaped.append(current);
            }
        }

        final String body = unescaped != null ? unescaped.toString() : details.substring(bodyStart, bodyEnd);
        return Component.text(body, baseStyle.color(TextColor.color(rgb)));

    }

    private static int parseHexRgb(
            final @NotNull String text,
            final int start
    ) {

        int rgb = 0;

        for (int offset = 0; offset < 6; offset++) {
            final int digit = Character.digit(text.charAt(start + offset), 16);

            if (digit < 0) {
                return -1;
            }

            rgb = (rgb << 4) | digit;
        }

        return rgb;

    }

    private static boolean isPlainText(
            final @NotNull String text
    ) {

        for (int index = 0; index < text.length(); index++) {
            final char current = text.charAt(index);

            if (current == '<' || current == '&' || current == '\u00A7') {
                return false;
            }
        }

        return true;

    }

}
