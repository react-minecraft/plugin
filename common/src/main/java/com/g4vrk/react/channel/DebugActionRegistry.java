package com.g4vrk.react.channel;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.api.channel.CheckReport;
import com.g4vrk.react.api.channel.impl.ReportChannel;
import com.g4vrk.react.config.model.CheckConfig;
import com.g4vrk.react.text.PreparedText;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.kyori.adventure.audience.Audience;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Shows debug lines with the {@code debug} actions of the check they came from.
 *
 * <p>PlaceholderResolver: {@code <player>}, {@code <check>}, {@code <violations>} (also {@code <vl>})
 * and {@code <details>}, the line itself.</p>
 */
public final class DebugActionRegistry implements ReportChannel.Delivery, AutoCloseable {

    private static final Pattern TEXT_ACTION = Pattern.compile(
            "^\\s*\\[(?:msg|message|actionbar|bar|title|show-title|broadcast|bc|broadcast-actionbar|broadcast-bar|bcbar|broadcast-title|bctitle)]",
            Pattern.CASE_INSENSITIVE
    );

    private final ActionParser<Audience> parser;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "React-Debug");
        thread.setDaemon(true);
        return thread;
    });

    private volatile Map<String, List<Step>> actions = Map.of();

    public DebugActionRegistry(
            final @NotNull ActionParser<Audience> parser,
            final @NotNull Map<String, CheckConfig> checks
    ) {

        this.parser = parser;
        this.checks(checks);

    }

    public void checks(
            final @NotNull Map<String, CheckConfig> checks
    ) {

        final Map<String, List<Step>> parsed = new Object2ObjectOpenHashMap<>(checks.size());
        checks.forEach((id, config) -> {
            final List<String> lines = config.debug();
            final List<Step> steps = new ArrayList<>(lines.size());
            for (final String line : lines) {
                steps.add(new Step(this.parser.parseAll(List.of(line)), TEXT_ACTION.matcher(line).find()));
            }
            parsed.put(id, List.copyOf(steps));
        });
        this.actions = parsed;

    }

    @Override
    public void deliver(
            final @NotNull Audience recipient,
            final @NotNull CheckReport report
    ) {

        final List<Step> steps = this.actions.get(report.checkId());

        if (steps == null || steps.isEmpty()) {
            return;
        }

        try {
            this.executor.execute(() -> run(steps, List.of(recipient), report));
        } catch (final RejectedExecutionException ignored) {
            /*
             * Closed while the plugin is shutting down.
             */
        }

    }

    @Override
    public void deliver(
            final @NotNull Collection<Audience> recipients,
            final @NotNull CheckReport report
    ) {

        final List<Step> steps = this.actions.get(report.checkId());

        if (steps == null || steps.isEmpty() || recipients.isEmpty()) {
            return;
        }

        final List<Audience> snapshot = List.copyOf(recipients);

        try {
            this.executor.execute(() -> run(steps, snapshot, report));
        } catch (final RejectedExecutionException ignored) {
            /*
             * Closed while the plugin is shutting down.
             */
        }

    }

    /**
     * Stops the debug delivery thread.
     *
     * @since 2.0.2
     */
    @Override
    public void close() {

        this.executor.shutdown();

    }

    private static void run(
            final @NotNull List<Step> steps,
            final @NotNull List<Audience> recipients,
            final @NotNull CheckReport report
    ) {

        final String violations = String.valueOf(report.violations());
        final UnaryOperator<String> plain = text -> text
                .replace("<player>", report.playerName())
                .replace("<check>", report.check())
                .replace("<violations>", violations)
                .replace("<vl>", violations)
                .replace("<details>", report.details());

        PreparedText.values(report.playerName(), report.check(), violations, report.details());

        try {
            for (final Step step : steps) {
                final UnaryOperator<String> resolver = step.text() ? DebugActionRegistry::tokens : plain;

                for (final Audience recipient : recipients) {
                    step.actions().run(recipient, resolver);
                }
            }
        } finally {
            PreparedText.clear();
        }

    }

    private static @NotNull String tokens(
            final @NotNull String text
    ) {

        return text
                .replace("<player>", PreparedText.PLAYER)
                .replace("<check>", PreparedText.CHECK)
                .replace("<violations>", PreparedText.VIOLATIONS)
                .replace("<vl>", PreparedText.VIOLATIONS)
                .replace("<details>", PreparedText.DETAILS);

    }

    private record Step(
            @NotNull ExecutableActionList<? super Audience> actions,
            boolean text
    ) {

    }

}
