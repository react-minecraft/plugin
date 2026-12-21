package com.g4vrk.react.history.printer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies model labels in history, including records from third-party RCPs.
 */
final class InferenceHistoryPrinterTest {

    @Test
    void displaysModelWeightsAndSeparatePreviewBadge() {

        assertEquals("React Neuron 2.0 (×1)", InferenceHistoryPrinter.formatModel("flower/baseline"));
        assertEquals("React Layer 2.0 (×2)", InferenceHistoryPrinter.formatModel("flower/ultra"));
        final Component mind = MiniMessage.miniMessage().deserialize(InferenceHistoryPrinter.formatModel("vector/preview"));
        assertEquals("React Mind 1.0 (×4) [Preview]", PlainTextComponentSerializer.plainText().serialize(mind));

    }

    @Test
    void resolvesCanonicalIdsAndHistoricalAliasesIdentically() {

        assertEquals(InferenceHistoryPrinter.formatModel("flower/baseline"), InferenceHistoryPrinter.formatModel("neuron"));
        assertEquals(InferenceHistoryPrinter.formatModel("flower/ultra"), InferenceHistoryPrinter.formatModel("layer"));
        assertEquals(InferenceHistoryPrinter.formatModel("vector/preview"), InferenceHistoryPrinter.formatModel("mind"));

    }

    @Test
    void preservesUnknownModelsAsPlainText() {

        assertEquals("unknown", InferenceHistoryPrinter.formatModel(null));
        final Component custom = MiniMessage.miniMessage().deserialize(InferenceHistoryPrinter.formatModel("custom/<red>model"));
        assertEquals("custom/<red>model", PlainTextComponentSerializer.plainText().serialize(custom));

    }

}
