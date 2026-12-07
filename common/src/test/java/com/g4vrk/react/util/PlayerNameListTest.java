package com.g4vrk.react.util;

import com.g4vrk.react.config.model.ActionsConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the name limit and Russian plural forms of {@link PlayerNameList}.
 */
class PlayerNameListTest {

    private static final ActionsConfig.TextAction TEXTS = new ActionsConfig.TextAction(
            "",
            "",
            "",
            "",
            "",
            "",
            "<count> игрок",
            "<count> игрока",
            "<count> игроков",
            Map.of(),
            "",
            "d",
            "h",
            "m",
            "s"
    );

    @Test
    void listsNamesUpToLimit() {

        assertEquals("", PlayerNameList.format(List.of(), TEXTS));
        assertEquals("a", PlayerNameList.format(List.of("a"), TEXTS));
        assertEquals("a, b, c", PlayerNameList.format(List.of("a", "b", "c"), TEXTS));

    }

    @Test
    void countsPlayersAboveLimit() {

        assertEquals("4 игрока", PlayerNameList.format(names(4), TEXTS));
        assertEquals("5 игроков", PlayerNameList.format(names(5), TEXTS));
        assertEquals("11 игроков", PlayerNameList.format(names(11), TEXTS));
        assertEquals("12 игроков", PlayerNameList.format(names(12), TEXTS));
        assertEquals("14 игроков", PlayerNameList.format(names(14), TEXTS));
        assertEquals("21 игрок", PlayerNameList.format(names(21), TEXTS));
        assertEquals("23 игрока", PlayerNameList.format(names(23), TEXTS));
        assertEquals("111 игроков", PlayerNameList.format(names(111), TEXTS));

    }

    private static List<String> names(
            final int count
    ) {

        final List<String> names = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            names.add("p" + index);
        }
        return names;

    }

}
