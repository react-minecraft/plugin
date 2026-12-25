package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetTableTest {

    @Test
    void keepsNearestWithAttackedAndCloseCrystal() {

        final TargetTable table = new TargetTable();
        for (int id = 1; id <= 10; id++) {
            table.add(target(id, false, id * 0.1D));
        }
        table.add(target(20, false, 11.0D));
        table.add(target(21, true, 5.0D));
        table.add(target(22, false, 30.0D));

        final List<Integer> selected = table.select(0.0D, 0.0D, 0.0D, 20).stream().map(target -> target.id).toList();

        assertEquals(TargetTable.NEAREST, selected.size());
        assertTrue(selected.containsAll(List.of(20, 21, 1, 2)));
        assertTrue(!selected.contains(22) && !selected.contains(10));

    }

    private static @NotNull Target target(
            final int id,
            final boolean crystal,
            final double x
    ) {

        final Target target = new Target(id, "minecraft:player", crystal);
        target.x = x;
        return target;

    }

}
