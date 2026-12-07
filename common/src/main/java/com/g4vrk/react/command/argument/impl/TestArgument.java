package com.g4vrk.react.command.argument.impl;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.React;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.api.channel.CheckReport;
import com.g4vrk.react.api.channel.registry.BuiltinChannelRegistry;
import com.g4vrk.react.api.event.channel.AlertEvent;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.check.impl.aim.AimAI;
import com.g4vrk.react.command.argument.LocalArgument;
import com.g4vrk.react.command.builder.CommandBuilderFactory;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.platform.command.PlatformCommandBridge;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.react.player.registry.PlayerRegistry;
import net.kyori.adventure.audience.Audience;
import org.incendo.cloud.Command;
import org.incendo.cloud.key.CloudKey;
import org.incendo.cloud.parser.standard.DoubleParser;
import org.incendo.cloud.parser.standard.StringParser;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * {@code /react test}: safe dev and QA tools. Nothing here punishes, changes violation levels
 * or writes analysis history.
 */
public final class TestArgument extends LocalArgument implements ReloadObserver<ActionsConfig> {

    private static final String DEFAULT_CHECK = "aim-ai";
    private static final double DEFAULT_VL = 1.0D;
    private static final double DEFAULT_PROBABILITY = 0.97D;
    private static final String DETAILS = "[TEST] synthetic test";

    private static final CloudKey<PlatformPlayer> PLAYER = CloudKey.of("player", PlatformPlayer.class);
    private static final CloudKey<String> CHECK = CloudKey.of("check", String.class);
    private static final CloudKey<Double> VL = CloudKey.of("vl", Double.class);
    private static final CloudKey<Double> PROBABILITY = CloudKey.of("probability", Double.class);

    private final CommandBuilderFactory builderFactory;
    private final PlatformCommandBridge platformCommands;
    private final ActionParser<Audience> actionParser;
    private final PlayerRegistry playerRegistry;

    private volatile ExecutableActionList<? super Audience> usage;
    private volatile ExecutableActionList<? super Audience> alertSent;
    private volatile ExecutableActionList<? super Audience> inference;
    private volatile ExecutableActionList<? super Audience> noPlayer;
    private volatile String flagged;
    private volatile String clean;

    public TestArgument(
            final @NotNull CommandBuilderFactory builderFactory,
            final @NotNull PlatformCommandBridge platformCommands,
            final @NotNull ActionParser<Audience> actionParser,
            final @NotNull ActionsConfig config,
            final @NotNull PlayerRegistry playerRegistry
    ) {

        this.builderFactory = builderFactory;
        this.platformCommands = platformCommands;
        this.actionParser = actionParser;
        this.playerRegistry = playerRegistry;
        this.onReload(config);

    }

    @Override
    public void onReload(
            final @NotNull ActionsConfig config
    ) {

        final ActionsConfig.TestAction test = config.test();
        this.usage = actionParser.parseAll(test.usage());
        this.alertSent = actionParser.parseAll(test.alertSent());
        this.inference = actionParser.parseAll(test.inference());
        this.noPlayer = actionParser.parseAll(test.noPlayer());
        this.flagged = test.flagged();
        this.clean = test.clean();

    }

    @Override
    public @NotNull Command.Builder<PlatformSender> build() {

        return root().handler(context -> usage.run(context.sender()));

    }

    /**
     * Gives {@code /react test}, and a literal for each of {@code alert} and {@code inference},
     * so that the client colors the nodes apart.
     *
     * @return the builders
     */
    @Override
    public @NotNull List<Command.Builder<PlatformSender>> builds() {

        final List<Command.Builder<PlatformSender>> builds = new ArrayList<>(3);
        builds.add(build());
        builds.add(root()
                .literal("alert")
                .argument(platformCommands.singlePlayerArgument(PLAYER, false))
                .optional(
                        CHECK,
                        StringParser.stringParser(),
                        SuggestionProvider.blocking((context, input) -> {
                            final Set<String> checkIds = React.INSTANCE.configs().checks().keySet();
                            final List<Suggestion> suggestions = new ArrayList<>(checkIds.size());
                            for (final String checkId : checkIds) {
                                suggestions.add(Suggestion.suggestion(checkId));
                            }
                            return suggestions;
                        })
                )
                .optional(VL, DoubleParser.doubleParser(0.0D))
                .handler(context -> {
                    final PlatformSender sender = context.sender();
                    final Target target = target(sender, context.getOrDefault(PLAYER, null));
                    if (target == null) {
                        noPlayer.run(sender);
                        return;
                    }

                    final String check = context.getOrDefault(CHECK, DEFAULT_CHECK);
                    final double vl = context.getOrDefault(VL, DEFAULT_VL);
                    final CheckReport report = new CheckReport(target.id(), target.name(), check, check, vl, DETAILS);

                    final AlertEvent event = React.INSTANCE.events().post(new AlertEvent(report));
                    if (!event.cancelled()) {
                        BuiltinChannelRegistry.ALERTS.publish(event.report());
                    }

                    alertSent.run(
                            sender,
                            text -> text
                                    .replace("<player>", target.name())
                                    .replace("<check>", check)
                                    .replace("<vl>", String.valueOf(vl))
                    );
                }));
        builds.add(root()
                .literal("inference")
                .argument(platformCommands.singlePlayerArgument(PLAYER, false))
                .optional(PROBABILITY, DoubleParser.doubleParser(0.0D, 1.0D))
                .handler(context -> {
                    final PlatformSender sender = context.sender();
                    final Target target = target(sender, context.getOrDefault(PLAYER, null));
                    if (target == null) {
                        noPlayer.run(sender);
                        return;
                    }

                    final double probability = context.getOrDefault(PROBABILITY, DEFAULT_PROBABILITY);
                    final String verdict = AimAI.isFlagged(probability) ? flagged : clean;
                    final String percent = percent(probability);
                    final String threshold = percent(AimAI.DECISION_THRESHOLD);

                    inference.run(
                            sender,
                            text -> text
                                    .replace("<player>", target.name())
                                    .replace("<probability>", percent)
                                    .replace("<threshold>", threshold)
                                    .replace("<verdict>", verdict)
                    );
                }));
        return builds;

    }

    private @NotNull Command.Builder<PlatformSender> root() {

        return builderFactory.create()
                .literal("test")
                .permission("react.command.test");

    }

    /**
     * Picks the chosen player, else the sender, else the first online tracked player.
     */
    private Target target(
            final @NotNull PlatformSender sender,
            final PlatformPlayer chosen
    ) {

        final PlatformPlayer player = chosen != null ? chosen : sender.asPlayer();
        if (player != null) {
            return new Target(player.uniqueId(), player.name());
        }

        final List<TrackedPlayerImpl> online = playerRegistry.snapshot();
        if (online.isEmpty()) {
            return null;
        }

        final TrackedPlayerImpl first = online.get(0);
        return new Target(first.uniqueId(), first.name());

    }

    private static @NotNull String percent(
            final double probability
    ) {

        return String.format(Locale.ROOT, "%.1f", probability * 100.0D);

    }

    private record Target(@NotNull UUID id, @NotNull String name) {
    }

}
