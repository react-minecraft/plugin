package com.g4vrk.react.util;

import com.g4vrk.react.config.model.ActionsConfig;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Joins player names for command replies: a short list stays as names, a long one becomes a
 * counted phrase such as {@code 5 players} so that the message fits one chat line.
 */
public final class PlayerNameList {

    /**
     * How many names are listed; one more player turns the list into a counted phrase.
     */
    public static final int LIMIT = 3;

    private PlayerNameList() {

        throw new UnsupportedOperationException("Utility class");

    }

    /**
     * Formats the names.
     *
     * @param names the player names
     * @param texts the counted phrases from {@code texts.players-*}
     * @return the names joined by commas, or the counted phrase when there are more than {@link #LIMIT}
     */
    public static @NotNull String format(
            final @NotNull List<String> names,
            final @NotNull ActionsConfig.TextAction texts
    ) {

        final int count = names.size();
        if (count <= LIMIT) {
            return String.join(", ", names);
        }
        return form(count, texts).replace("<count>", String.valueOf(count));

    }

    /**
     * Picks the Slavic plural form: one for 1, 21 and so on, few for 2-4, many otherwise.
     * Languages with two forms repeat their plural in {@code few} and {@code many}.
     */
    private static @NotNull String form(
            final int count,
            final @NotNull ActionsConfig.TextAction texts
    ) {

        final int tens = count % 100;
        final int units = count % 10;
        if (units == 1 && tens != 11) {
            return texts.playersOne();
        }
        if (units >= 2 && units <= 4 && (tens < 12 || tens > 14)) {
            return texts.playersFew();
        }
        return texts.playersMany();

    }

}
