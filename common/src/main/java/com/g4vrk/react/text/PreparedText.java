package com.g4vrk.react.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.Style;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Compiles configured action text once into static {@link Component} segments and dynamic slots,
 * assembling each report by appending pre-rendered static parts with plain runtime values without
 * re-parsing markup on the hot path.
 *
 * <p>If a template splits a placeholder across formatting nodes (for example a gradient across
 * {@code <player>}) or embeds a placeholder inside a non-text node, it falls back to parsing the
 * filled string so unusual configurations keep their exact appearance.</p>
 *
 * @since 2.0.2
 */
public final class PreparedText {

    public static final String PLAYER = token('p');
    public static final String CHECK = token('c');
    public static final String VIOLATIONS = token('v');
    public static final String DETAILS = token('d');

    private static final int SLOT_PLAYER = 0;
    private static final int SLOT_CHECK = 1;
    private static final int SLOT_VIOLATIONS = 2;
    private static final int SLOT_DETAILS = 3;

    private static final char OPEN = '\uE000';
    private static final char CLOSE = '\uE001';
    private static final int TOKEN_LENGTH = 3;
    private static final int MAX_TEMPLATES = 256;
    private static final String[] TOKENS = {PLAYER, CHECK, VIOLATIONS, DETAILS};
    private static final ThreadLocal<ReportContext> CONTEXT = new ThreadLocal<>();

    private final Function<String, Component> parser;
    private final ConcurrentHashMap<String, CompiledTemplate> templates = new ConcurrentHashMap<>();

    public PreparedText(
            final @NotNull Function<String, Component> parser
    ) {

        this.parser = parser;

    }

    private static @NotNull String token(
            final char name
    ) {

        return String.valueOf(OPEN) + name + CLOSE;

    }

    /**
     * Binds the report values used by {@link #render(String)} on the calling thread.
     *
     * <p>When the same report is sent to several recipients inside one binding, each template is
     * assembled once and the resulting immutable {@link Component} is reused for every recipient.</p>
     *
     * @param player     the player name
     * @param check      the check name
     * @param violations the violation level
     * @param details    the check details
     */
    public static void values(
            final @NotNull String player,
            final @NotNull String check,
            final @NotNull String violations,
            final @NotNull String details
    ) {

        CONTEXT.set(new ReportContext(player, check, violations, details));

    }

    /**
     * Clears the report values bound to the calling thread.
     */
    public static void clear() {

        CONTEXT.remove();

    }

    /**
     * Renders configured text, reusing pre-rendered static segments and per-report components.
     *
     * @param text the configured text, possibly holding report value tokens
     * @return the rendered component
     */
    public @NotNull Component render(
            final @NotNull String text
    ) {

        final ReportContext context = CONTEXT.get();

        if (context == null || text.indexOf(OPEN) < 0) {
            return this.parser.apply(text);
        }

        final Component reused = context.cached(text);

        if (reused != null) {
            return reused;
        }

        CompiledTemplate template = this.templates.get(text);

        if (template == null) {
            template = this.compile(text);

            if (this.templates.size() >= MAX_TEMPLATES) {
                this.templates.clear();
            }

            this.templates.put(text, template);
        }

        final Component rendered = template.fallback()
                ? this.parser.apply(fill(text, context.values()))
                : template.assemble(context, this.parser);
        context.cache(text, rendered);
        return rendered;

    }

    /**
     * Tells whether a compiled fast-path template is cached for the given text.
     *
     * @param text the configured text
     * @return {@code true} when a compiled template is present in cache
     */
    public boolean hasCached(
            final @NotNull String text
    ) {

        return this.templates.containsKey(text);

    }

    /**
     * Returns whether a cached entry uses the pre-compiled segment fast path.
     *
     * @param text the configured text
     * @return {@code true} when compiled into static and dynamic segments
     */
    public boolean isCompiled(
            final @NotNull String text
    ) {

        final CompiledTemplate template = this.templates.get(text);
        return template != null && !template.fallback();

    }

    private @NotNull CompiledTemplate compile(
            final @NotNull String rawText
    ) {

        final Component parsed = this.parser.apply(rawText);
        final List<Part> parts = new ArrayList<>();
        final int[] found = new int[TOKENS.length];

        if (!flatten(parsed, Style.empty(), parts, found)) {
            return CompiledTemplate.FALLBACK;
        }

        for (int index = 0; index < TOKENS.length; index++) {
            if (count(rawText, TOKENS[index]) != found[index]) {
                return CompiledTemplate.FALLBACK;
            }
        }

        final List<Part> merged = coalesce(parts);
        return new CompiledTemplate(merged.toArray(Part[]::new), false);

    }

    private static boolean flatten(
            final @NotNull Component component,
            final @NotNull Style inherited,
            final @NotNull List<Part> out,
            final int @NotNull [] found
    ) {

        final String command = ReportCommand.read(component.clickEvent());
        if (command != null && command.contains(PLAYER)) {
            final List<Part> label = new ArrayList<>();
            found[SLOT_PLAYER] += count(command, PLAYER);
            if (!flatten(component.clickEvent(null), inherited, label, found)) {
                return false;
            }
            out.add(new CommandPart(command, coalesce(label).toArray(Part[]::new)));
            return true;
        }
        if (!containsOpen(component)) {
            final Component styled = inherited.isEmpty()
                    ? component
                    : component.style(inherited.merge(component.style()));
            out.add(new StaticPart(styled));
            return true;
        }

        if (!(component instanceof final TextComponent text)) {
            return false;
        }

        final Style effective = inherited.isEmpty()
                ? text.style()
                : inherited.merge(text.style());
        final String content = text.content();

        if (!content.isEmpty()) {
            if (!splitTokens(content, effective, out, found)) {
                return false;
            }
        }

        for (final Component child : text.children()) {
            if (!flatten(child, effective, out, found)) {
                return false;
            }
        }

        return true;

    }

    private static boolean splitTokens(
            final @NotNull String content,
            final @NotNull Style style,
            final @NotNull List<Part> out,
            final int @NotNull [] found
    ) {

        int cursor = 0;
        final int length = content.length();

        while (cursor < length) {
            final int open = content.indexOf(OPEN, cursor);

            if (open < 0) {
                out.add(new StaticPart(Component.text(content.substring(cursor), style)));
                return true;
            }

            if (open > cursor) {
                out.add(new StaticPart(Component.text(content.substring(cursor, open), style)));
            }

            if (open + TOKEN_LENGTH > length || content.charAt(open + 2) != CLOSE) {
                return false;
            }

            final int slot = slotFor(content.charAt(open + 1));

            if (slot < 0) {
                return false;
            }

            found[slot]++;
            out.add(new SlotPart(slot, style));
            cursor = open + TOKEN_LENGTH;
        }

        return true;

    }

    private static @NotNull List<Part> coalesce(
            final @NotNull List<Part> parts
    ) {

        final List<Part> result = new ArrayList<>(parts.size());
        int index = 0;

        while (index < parts.size()) {
            final Part part = parts.get(index);

            if (!(part instanceof final StaticPart first)) {
                result.add(part);
                index++;
                continue;
            }

            int end = index + 1;

            while (end < parts.size() && parts.get(end) instanceof StaticPart) {
                end++;
            }

            if (end == index + 1) {
                result.add(first);
            } else {
                final TextComponent.Builder builder = Component.text();

                for (int cursor = index; cursor < end; cursor++) {
                    builder.append(((StaticPart) parts.get(cursor)).component());
                }

                result.add(new StaticPart(builder.build()));
            }

            index = end;
        }

        return result;

    }

    private static int slotFor(
            final char marker
    ) {

        return switch (marker) {
            case 'p' -> SLOT_PLAYER;
            case 'c' -> SLOT_CHECK;
            case 'v' -> SLOT_VIOLATIONS;
            case 'd' -> SLOT_DETAILS;
            default -> -1;
        };

    }

    private static boolean containsOpen(
            final @NotNull Component component
    ) {

        final String command = ReportCommand.read(component.clickEvent());
        if (command != null && command.indexOf(OPEN) >= 0) {
            return true;
        }
        if (component instanceof final TextComponent text && text.content().indexOf(OPEN) >= 0) {
            return true;
        }

        for (final Component child : component.children()) {
            if (containsOpen(child)) {
                return true;
            }
        }

        return false;

    }

    private static @NotNull String fill(
            final @NotNull String text,
            final @NotNull String @NotNull [] values
    ) {

        String result = text;

        for (int index = 0; index < TOKENS.length; index++) {
            result = result.replace(TOKENS[index], values[index]);
        }

        return result;

    }

    private static int count(
            final @NotNull String text,
            final @NotNull String token
    ) {

        int count = 0;
        int from = text.indexOf(token);

        while (from >= 0) {
            count++;
            from = text.indexOf(token, from + token.length());
        }

        return count;

    }

    private interface Part {

        void append(
                @NotNull TextComponent.Builder builder,
                @NotNull ReportContext context,
                @NotNull Function<String, Component> parser
        );

    }

    /**
     * Substitutes only the player argument into a pre-parsed link. Runtime names never
     * re-enter the markup parser or add command arguments.
     */
    private record CommandPart(
            @NotNull String command,
            @NotNull Part @NotNull [] label
    ) implements Part {

        @Override
        public void append(
                final @NotNull TextComponent.Builder builder,
                final @NotNull ReportContext context,
                final @NotNull Function<String, Component> parser
        ) {

            final TextComponent.Builder link = Component.text();
            final String name = context.values()[SLOT_PLAYER];
            if (validName(name)) {
                link.clickEvent(ClickEvent.runCommand(this.command.replace(PLAYER, name)));
            }
            for (final Part part : this.label) {
                part.append(link, context, parser);
            }
            builder.append(link.build());

        }

        private static boolean validName(
                final @NotNull String name
        ) {

            if (name.isEmpty() || name.length() > 64) {
                return false;
            }
            for (int i = 0; i < name.length(); i++) {
                final char ch = name.charAt(i);
                if (!Character.isLetterOrDigit(ch) && ch != '_' && ch != '.' && ch != '-') {
                    return false;
                }
            }
            return true;

        }

    }

    private record StaticPart(
            @NotNull Component component
    ) implements Part {

        @Override
        public void append(
                final @NotNull TextComponent.Builder builder,
                final @NotNull ReportContext context,
                final @NotNull Function<String, Component> parser
        ) {

            builder.append(this.component);

        }

    }

    private record SlotPart(
            int slot,
            @NotNull Style style
    ) implements Part {

        @Override
        public void append(
                final @NotNull TextComponent.Builder builder,
                final @NotNull ReportContext context,
                final @NotNull Function<String, Component> parser
        ) {

            final String value = context.values()[this.slot];

            if (this.slot == SLOT_DETAILS) {
                final Component rendered = PreparedDetailsParser.render(value, this.style, parser);

                if (rendered != Component.empty()) {
                    builder.append(rendered);
                }

                return;
            }

            if (!value.isEmpty()) {
                builder.append(Component.text(value, this.style));
            }

        }

    }

    private record CompiledTemplate(
            @NotNull Part @NotNull [] parts,
            boolean fallback
    ) {

        private static final CompiledTemplate FALLBACK = new CompiledTemplate(new Part[0], true);

        private @NotNull Component assemble(
                final @NotNull ReportContext context,
                final @NotNull Function<String, Component> parser
        ) {

            if (this.parts.length == 0) {
                return Component.empty();
            }

            if (this.parts.length == 1 && this.parts[0] instanceof final StaticPart only) {
                return only.component();
            }

            final TextComponent.Builder builder = Component.text();

            for (final Part part : this.parts) {
                part.append(builder, context, parser);
            }

            return builder.build();

        }

    }

    private static final class ReportContext {

        private final String[] values;
        private @Nullable String firstKey;
        private @Nullable Component firstValue;
        private @Nullable String secondKey;
        private @Nullable Component secondValue;

        private ReportContext(
                final @NotNull String player,
                final @NotNull String check,
                final @NotNull String violations,
                final @NotNull String details
        ) {

            this.values = new String[]{player, check, violations, details};

        }

        private @NotNull String @NotNull [] values() {

            return this.values;

        }

        private @Nullable Component cached(
                final @NotNull String template
        ) {

            if (template.equals(this.firstKey)) {
                return this.firstValue;
            }

            if (template.equals(this.secondKey)) {
                return this.secondValue;
            }

            return null;

        }

        private void cache(
                final @NotNull String template,
                final @NotNull Component component
        ) {

            if (this.firstKey == null) {
                this.firstKey = template;
                this.firstValue = component;
            } else if (this.secondKey == null) {
                this.secondKey = template;
                this.secondValue = component;
            }

        }

    }

}
