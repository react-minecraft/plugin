package com.g4vrk.react.channel;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.api.channel.CheckReport;
import com.g4vrk.react.api.channel.impl.ReportChannel;
import com.g4vrk.react.text.PreparedText;
import net.kyori.adventure.audience.Audience;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Runs an action list from {@code actions.yml} for every report a recipient gets.
 *
 * <p>PlaceholderResolver: {@code <player>}, {@code <check>}, {@code <violations>} (also {@code <vl>})
 * and {@code <details>}.</p>
 *
 * <p>Reports are assembled and delivered on a dedicated daemon thread so formatting and message
 * fan-out stay off the server thread. When a report targets multiple recipients, each text action
 * is built once and reused across every recipient.</p>
 */
public final class ReportActionRegistry implements ReportChannel.Delivery, AutoCloseable {

    private static final Pattern TEXT_ACTION = Pattern.compile(
            "^\\s*\\[(?:msg|message|actionbar|bar|title|show-title|broadcast|bc|broadcast-actionbar|broadcast-bar|bcbar|broadcast-title|bctitle)]",
            Pattern.CASE_INSENSITIVE
    );

    private final ActionParser<Audience> parser;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        final Thread thread = new Thread(runnable, "React-Actions");
        thread.setDaemon(true);
        return thread;
    });

    private volatile List<Step> steps = List.of();

    public ReportActionRegistry(
            final @NotNull ActionParser<Audience> parser,
            final @NotNull List<String> actions
    ) {

        this.parser = parser;
        this.actions(actions);

    }

    public void actions(
            final @NotNull List<String> actions
    ) {

        final List<Step> parsed = new ArrayList<>(actions.size());

        for (final String line : actions) {
            parsed.add(new Step(this.parser.parseAll(List.of(line)), TEXT_ACTION.matcher(line).find()));
        }

        this.steps = List.copyOf(parsed);

    }

    @Override
    public void deliver(
            final @NotNull Audience recipient,
            final @NotNull CheckReport report
    ) {

        final List<Step> current = this.steps;

        if (current.isEmpty()) {
            return;
        }

        try {
            this.executor.execute(() -> runSingle(current, recipient, report));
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

        final List<Step> current = this.steps;

        if (current.isEmpty() || recipients.isEmpty()) {
            return;
        }

        final List<Audience> snapshot = List.copyOf(recipients);

        try {
            this.executor.execute(() -> runBatch(current, snapshot, report));
        } catch (final RejectedExecutionException ignored) {
            /*
             * Closed while the plugin is shutting down.
             */
        }

    }

    /**
     * Stops the delivery thread. Reports queued before the call are still delivered.
     *
     * @since 2.0.2
     */
    @Override
    public void close() {

        this.executor.shutdown();

    }

    private static void runSingle(
            final @NotNull List<Step> steps,
            final @NotNull Audience recipient,
            final @NotNull CheckReport report
    ) {

        final String violations = String.valueOf(report.violations());
        final UnaryOperator<String> plain = plainPlaceholders(report, violations);

        PreparedText.values(report.playerName(), report.check(), violations, report.details());

        try {
            for (final Step step : steps) {
                step.actions().run(recipient, step.text() ? ReportActionRegistry::tokens : plain);
            }
        } finally {
            PreparedText.clear();
        }

    }

    private static void runBatch(
            final @NotNull List<Step> steps,
            final @NotNull List<Audience> recipients,
            final @NotNull CheckReport report
    ) {

        final String violations = String.valueOf(report.violations());
        final UnaryOperator<String> plain = plainPlaceholders(report, violations);

        PreparedText.values(report.playerName(), report.check(), violations, report.details());

        try {
            for (final Step step : steps) {
                final UnaryOperator<String> resolver = step.text() ? ReportActionRegistry::tokens : plain;

                for (final Audience recipient : recipients) {
                    step.actions().run(recipient, resolver);
                }
            }
        } finally {
            PreparedText.clear();
        }

    }

    private static @NotNull UnaryOperator<String> plainPlaceholders(
            final @NotNull CheckReport report,
            final @NotNull String violations
    ) {

        return text -> text
                .replace("<player>", report.playerName())
                .replace("<check>", report.check())
                .replace("<violations>", violations)
                .replace("<vl>", violations)
                .replace("<details>", report.details());

    }

    /**
     * Puts a fixed token in place of every report value so templates compile once.
     */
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

    /**
     * One configured line. Text lines render through {@link PreparedText}; the rest fill values directly.
     */
    private record Step(
            @NotNull ExecutableActionList<? super Audience> actions,
            boolean text
    ) {

    }

}
