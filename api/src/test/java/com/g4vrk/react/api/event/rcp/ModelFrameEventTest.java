package com.g4vrk.react.api.event.rcp;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies the schema version contract of {@link ModelFrameEvent}.
 */
class ModelFrameEventTest {

    private static final List<String> COLUMNS = List.of("a", "b");

    @Test
    void legacyConstructorReportsUnknownSchema() {

        final ModelFrameEvent event = new ModelFrameEvent("vector", UUID.randomUUID(), COLUMNS, new float[]{1.0F, 2.0F}, true);

        assertEquals(ModelFrameEvent.UNKNOWN_SCHEMA, event.schema());
        assertEquals(0, ModelFrameEvent.UNKNOWN_SCHEMA);

    }

    @Test
    void keepsReportedSchema() {

        final ModelFrameEvent event = new ModelFrameEvent("vector", UUID.randomUUID(), COLUMNS, new float[]{1.0F, 2.0F}, false, 3);

        assertEquals(3, event.schema());
        assertEquals(2, event.size());

    }

    @Test
    void rejectsNegativeSchema() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ModelFrameEvent("vector", UUID.randomUUID(), COLUMNS, new float[]{1.0F, 2.0F}, false, -1)
        );

    }

}
