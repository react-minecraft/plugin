package com.g4vrk.react.config;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Keeps the bundled {@code actions.yml} messages readable, checked on the resource text as written.
 *
 * <p>Tags are stripped before counting visible characters. Every multi-line {@code [msg]} group must
 * start and end with an empty visible line, as the {@code history.yml} footers do.</p>
 */
class ActionsResourceHygieneTest {

    private static final List<String> LANGUAGES = List.of("en", "ru");
    private static final int MAX_VISIBLE = 60;
    private static final Pattern MESSAGE_LINE = Pattern.compile("^\\s*- \"(\\[msg\\][^\"]*)\"\\s*$");
    private static final Pattern KEY = Pattern.compile("^\\s*([\\w-]+):\\s*$");
    private static final List<String> COMPOSED_KEYS = List.of(
            "list-header",
            "list-entry",
            "list-footer",
            "header",
            "entry",
            "entry-with-status",
            "react"
    );
    private static final Pattern TAG =Pattern.compile("<[^>]*>");

    @Test
    void messageLinesStayWithinSixtyVisibleCharacters() throws IOException {

        final List<String> violations = new ArrayList<>();
        for (final String language : LANGUAGES) {
            final List<String> lines = lines(language);
            for (int index = 0; index < lines.size(); index++) {
                final Matcher matcher = MESSAGE_LINE.matcher(lines.get(index));
                if (!matcher.matches()) {
                    continue;
                }
                final String visible = visible(matcher.group(1));
                if (visible.codePointCount(0, visible.length()) > MAX_VISIBLE) {
                    violations.add(language + ":" + (index + 1) + " " + visible);
                }
            }
        }
        assertTrue(
                violations.isEmpty(),
                () -> "Message lines over " + MAX_VISIBLE + " visible characters:\n" + String.join("\n", violations)
        );

    }

    @Test
    void multiLineMessageGroupsStartAndEndWithEmptyLine() throws IOException {

        final List<String> violations = new ArrayList<>();
        for (final String language : LANGUAGES) {
            final List<String> lines = lines(language);
            int index = 0;
            while (index < lines.size()) {
                if (!isMessage(lines.get(index))) {
                    index++;
                    continue;
                }
                final int start = index;
                while (index < lines.size() && isMessage(lines.get(index))) {
                    index++;
                }
                final int end = index - 1;
                if (end == start || composed(lines, start)) {
                    continue;
                }
                if (!visibleOf(lines.get(start)).isEmpty()) {
                    violations.add(language + ":" + (start + 1) + " first line is not empty: " + lines.get(start).strip());
                }
                if (!visibleOf(lines.get(end)).isEmpty()) {
                    violations.add(language + ":" + (end + 1) + " last line is not empty: " + lines.get(end).strip());
                }
            }
        }
        assertTrue(
                violations.isEmpty(),
                () -> "Multi-line [msg] groups without empty first/last line:\n" + String.join("\n", violations)
        );

    }

    /**
     * Keys whose lines the commands print one after another, so only the whole sequence is padded.
     */
    private static boolean composed(
            final List<String> lines,
            final int start
    ) {

        for (int index = start; index >= 0; index--) {
            final Matcher matcher = KEY.matcher(lines.get(index));
            if (matcher.matches()) {
                return COMPOSED_KEYS.contains(matcher.group(1));
            }
        }
        return false;

    }

    private static boolean isMessage(
            final String line
    ) {

        return MESSAGE_LINE.matcher(line).matches();

    }

    private static String visibleOf(
            final String line
    ) {

        final Matcher matcher = MESSAGE_LINE.matcher(line);
        return matcher.matches() ? visible(matcher.group(1)) : "";

    }

    private static String visible(
            final String message
    ) {

        return TAG.matcher(message.substring("[msg]".length())).replaceAll("").strip();

    }

    private static List<String> lines(
            final String language
    ) throws IOException {

        final String resource = "/" + language + "/actions.yml";
        try (InputStream in = Objects.requireNonNull(ActionsResourceHygieneTest.class.getResourceAsStream(resource), resource)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }

    }

}
