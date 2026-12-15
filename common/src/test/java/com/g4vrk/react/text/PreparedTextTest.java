package com.g4vrk.react.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class PreparedTextTest {

    private static String plain(final Component component) {

        return PlainTextComponentSerializer.plainText().serialize(component);

    }

    @Test
    void parsesTheTemplateOnceReusesStaticSegmentsAndRendersHexDetailsWithoutReparsing() {

        final AtomicInteger parses = new AtomicInteger();
        final MiniMessage mini = MiniMessage.miniMessage();
        final PreparedText prepared = new PreparedText(text -> {
            parses.incrementAndGet();
            return mini.deserialize(text);
        });
        final String template = "<b><gradient:#747474:#6C6C6C>⚡ ᴍᴏɴɪᴛᴏʀ</gradient></b> <dark_gray>»</dark_gray> "
                + "<white>Аналитика:</white> <color:#747474>" + PreparedText.PLAYER + "</color> "
                + "<dark_gray>→</dark_gray> <color:#747474>" + PreparedText.CHECK + "</color> "
                + "<gray>" + PreparedText.DETAILS + "</gray>";

        PreparedText.values("Steve", "Aim-AI", "1.0", "<color:#2eff00>0.097 (Flower Baseline)</color>");
        final Component first = prepared.render(template);
        final Component sameReport = prepared.render(template);
        PreparedText.values("Alex", "Aim-AI", "2.0", "<color:#ff1100>0.950 (Flower Ultra)</color>");
        final Component second = prepared.render(template);
        PreparedText.clear();

        assertEquals("⚡ ᴍᴏɴɪᴛᴏʀ » Аналитика: Steve → Aim-AI 0.097 (Flower Baseline)", plain(first));
        assertEquals("⚡ ᴍᴏɴɪᴛᴏʀ » Аналитика: Alex → Aim-AI 0.950 (Flower Ultra)", plain(second));
        assertSame(first, sameReport);
        assertSame(first.children().get(0), second.children().get(0));
        assertEquals(TextColor.color(0x2eff00), first.children().get(first.children().size() - 1).color());
        assertEquals(TextColor.color(0xff1100), second.children().get(second.children().size() - 1).color());
        assertEquals(1, parses.get());
        assertTrue(prepared.isCompiled(template));

    }

    @Test
    void fallsBackToParserForCustomMarkupInDetailsAndUnescapesFastHexColor() {

        final AtomicInteger parses = new AtomicInteger();
        final MiniMessage mini = MiniMessage.miniMessage();
        final PreparedText prepared = new PreparedText(text -> {
            parses.incrementAndGet();
            return mini.deserialize(text);
        });
        final String template = "<gray>" + PreparedText.DETAILS + "</gray>";

        PreparedText.values("Steve", "Aim-AI", "1.0", "<color:#11ff11>0.120 (\\<tag>)</color>");
        final Component escaped = prepared.render(template);
        assertEquals("0.120 (<tag>)", plain(escaped));
        assertEquals(1, parses.get());

        PreparedText.values("Steve", "Aim-AI", "1.0", "<red><b>custom</b></red>");
        final Component custom = prepared.render(template);
        PreparedText.clear();

        assertEquals("custom", plain(custom));
        assertEquals(2, parses.get());

    }

    @Test
    void parsesPerReportWhenATokenIsSplitByTheParser() {

        final AtomicInteger parses = new AtomicInteger();
        final PreparedText prepared = new PreparedText(text -> {
            parses.incrementAndGet();
            Component result = Component.empty();
            for (final char symbol : text.toCharArray()) {
                result = result.append(Component.text(symbol));
            }
            return result;
        });
        final String template = "a " + PreparedText.PLAYER;

        PreparedText.values("Steve", "c", "v", "d");
        final String first = plain(prepared.render(template));
        PreparedText.values("Alex", "c", "v", "d");
        final String second = plain(prepared.render(template));
        PreparedText.clear();

        assertEquals("a Steve", first);
        assertEquals("a Alex", second);
        assertFalse(prepared.isCompiled(template));
        assertEquals(3, parses.get());

    }

    @Test
    void cachesClickableReportLabelsAndNeverParsesPlayerNamesAsCommands() {

        final AtomicInteger parses = new AtomicInteger();
        final MiniMessage mini = MiniMessage.miniMessage();
        final PreparedText prepared = new PreparedText(raw -> {
            parses.incrementAndGet();
            return mini.deserialize(raw);
        });
        final String template = "<click:run_command:'/react history " + PreparedText.PLAYER + "'><red>"
                + PreparedText.PLAYER + "</red></click> <click:run_command:'/react menu flagged "
                + PreparedText.PLAYER + "'><aqua>▶</aqua></click>";
        try {
            for (final String name : new String[]{"Orion", "Lumen", ".Steve"}) {
                PreparedText.values(name, "Aim", "1", "");
                final Component line = prepared.render(template);
                assertEquals(name + " ▶", plain(line));
                assertEquals("/react history " + name, line.children().get(0).clickEvent().value());
                assertEquals("/react menu flagged " + name, line.children().get(2).clickEvent().value());
                assertSame(line, prepared.render(template));
            }
            PreparedText.values("Foo Bar", "Aim", "1", "");
            final Component invalid = prepared.render(template);
            assertEquals("Foo Bar ▶", plain(invalid));
            assertTrue(invalid.children().stream().allMatch(child -> child.clickEvent() == null));
            assertTrue(prepared.isCompiled(template));
            assertEquals(1, parses.get());
        } finally {
            PreparedText.clear();
        }

    }

    @Test
    void playerValuesNeverBecomeFormatting() {

        final MiniMessage mini = MiniMessage.miniMessage();
        final PreparedText prepared = new PreparedText(mini::deserialize);
        final String template = "<red>" + PreparedText.PLAYER + "</red>";

        PreparedText.values("<bold><green>Steve", "c", "v", "");
        final Component rendered = prepared.render(template);
        PreparedText.clear();

        assertEquals("<bold><green>Steve", plain(rendered));
        assertEquals(NamedTextColor.RED, rendered.children().get(0).color());

    }

    @Test
    void plainTextWithoutValuesIsParsedDirectly() {

        final PreparedText prepared = new PreparedText(Component::text);

        assertEquals("hello", plain(prepared.render("hello")));

    }

}
