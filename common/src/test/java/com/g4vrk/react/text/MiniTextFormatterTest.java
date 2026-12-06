package com.g4vrk.react.text;

import com.g4vrk.react.placeholder.registry.SimplePlaceholderRegistry;
import com.g4vrk.text.LegacySerializerRegistry;
import org.slf4j.helpers.NOPLogger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies MiniMessage formatting and placeholder substitution in {@link MiniTextFormatter}.
 */
class MiniTextFormatterTest {

    private final MiniTextFormatter formatter = new MiniTextFormatter(
            LegacySerializerRegistry.INSTANCE,
            new SimplePlaceholderRegistry(NOPLogger.NOP_LOGGER)
    );

    @Test
    void mixesLegacyCodesWithResolvers() {

        final Component component = formatter.format(
                "<white>Page &7<page> <link>open</link>",
                Placeholder.unparsed("page", "2 <red>"),
                TagResolver.resolver("link", Tag.styling(ClickEvent.runCommand("/next")))
        );

        assertEquals("Page 2 <red> open", PlainTextComponentSerializer.plainText().serialize(component));
        assertTrue(component.toString().contains("/next"));
        assertTrue(component.toString().contains(NamedTextColor.GRAY.toString()));

    }

    @Test
    void helpRootLinesRenderWithoutLeakingRawMiniMessageTags() throws Exception {

        for (final String resource : List.of("/ru/actions.yml", "/en/actions.yml")) {
            final YamlConfigurationLoader loader = YamlConfigurationLoader.builder()
                    .source(() -> new BufferedReader(new InputStreamReader(
                            Objects.requireNonNull(MiniTextFormatterTest.class.getResourceAsStream(resource)),
                            StandardCharsets.UTF_8
                    )))
                    .build();
            final ConfigurationNode root = loader.load();
            final List<String> lines = root.node("help", "root").getList(String.class, List.of());
            assertFalse(lines.isEmpty(), "help.root must not be empty in " + resource);
            final StringBuilder joined = new StringBuilder();
            for (final String rawLine : lines) {
                if (!rawLine.startsWith("[msg] ")) {
                    continue;
                }
                final Component rendered = formatter.format(rawLine.substring("[msg] ".length()));
                final String plain = PlainTextComponentSerializer.plainText().serialize(rendered);
                assertFalse(plain.contains("<dark_gray>"), "Raw <dark_gray> leaked in " + resource + ": " + plain);
                assertFalse(plain.contains("<color:"), "Raw <color:> leaked in " + resource + ": " + plain);
                assertFalse(plain.contains("<white>"), "Raw <white> leaked in " + resource + ": " + plain);
                joined.append(plain).append('\n');
            }
            if (resource.startsWith("/ru/")) {
                assertTrue(joined.toString().contains("/react bypass <игроки>"));
                assertTrue(joined.toString().contains("/react bypass remove <игроки>"));
            } else {
                assertTrue(joined.toString().contains("/react bypass <players>"));
                assertTrue(joined.toString().contains("/react bypass remove <players>"));
            }
        }

    }

}
