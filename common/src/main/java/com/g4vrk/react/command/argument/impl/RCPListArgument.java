package com.g4vrk.react.command.argument.impl;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.api.rcp.meta.RCPMetadata;
import com.g4vrk.react.command.CommandNoticePrinter;
import com.g4vrk.react.command.argument.LocalArgument;
import com.g4vrk.react.command.builder.CommandBuilderFactory;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.extension.environment.HostedRCPEnvironment;
import com.g4vrk.react.rcp.RCPHost;
import com.g4vrk.react.update.UpdateChannel;
import com.g4vrk.react.update.UpdateService;
import net.kyori.adventure.audience.Audience;
import org.incendo.cloud.Command;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * {@code /react rcps}: every loaded RCP, and how the React RCP was last updated.
 */
public final class RCPListArgument extends LocalArgument implements ReloadObserver<ActionsConfig> {

    private static final Pattern RAW_ERROR = Pattern.compile("^[\\w.]+(Exception|Error)\\b");

    private final CommandBuilderFactory builderFactory;
    private final ActionParser<Audience> actionParser;
    private final RCPHost host;
    private final UpdateService updates;
    private final CommandNoticePrinter notices;

    private volatile ExecutableActionList<? super Audience> header;
    private volatile ExecutableActionList<? super Audience> entry;
    private volatile ExecutableActionList<? super Audience> entryWithStatus;
    private volatile ExecutableActionList<? super Audience> react;
    private volatile ActionsConfig.TextAction texts;
    private volatile String unreachable;

    public RCPListArgument(
            final @NotNull CommandBuilderFactory builderFactory,
            final @NotNull ActionParser<Audience> actionParser,
            final @NotNull ActionsConfig config,
            final @NotNull RCPHost host,
            final @NotNull UpdateService updates,
            final @NotNull CommandNoticePrinter notices
    ) {

        this.builderFactory = builderFactory;
        this.actionParser = actionParser;
        this.host = host;
        this.updates = updates;
        this.notices = notices;
        this.onReload(config);

    }

    @Override
    public void onReload(final @NotNull ActionsConfig config) {

        final ActionsConfig.RcpAction rcps = config.rcps();
        this.header = actionParser.parseAll(rcps.header());
        this.entry = actionParser.parseAll(rcps.entry());
        this.entryWithStatus = actionParser.parseAll(rcps.entryWithStatus());
        this.react = actionParser.parseAll(rcps.react());
        this.unreachable = rcps.statusUnreachable();
        this.texts = config.texts();

    }

    @Override
    public @NotNull Command.Builder<PlatformSender> build() {

        return builderFactory.create()
                .literal("rcps")
                .permission("react.command.rcps")
                .handler(context -> {
                    final PlatformSender sender = context.sender();
                    final List<HostedRCPEnvironment> environments = host.environments();

                    run(header, sender, Map.of("<count>", Integer.toString(environments.size())));
                    for (final HostedRCPEnvironment environment : environments) {
                        final RCPMetadata metadata = environment.metadata();
                        final String status = environment.currentStatus();
                        run(
                                status == null ? entry : entryWithStatus,
                                sender,
                                Map.of(
                                        "<name>",
                                        metadata.name(),
                                        "<version>",
                                        metadata.version(),
                                        "<api>",
                                        Integer.toString(metadata.apiVersion()),
                                        "<status>",
                                        status == null ? "" : displayStatus(status)
                                )
                        );
                    }

                    final UpdateService.UpdateState reported = updates.reactRCPStatus();
                    final UpdateService.UpdateState status = reported == null
                            ? new UpdateService.UpdateState(null, UpdateChannel.RELEASE, null, "not checked")
                            : reported;
                    run(
                            react,
                            sender,
                            Map.of(
                                    "<version>",
                                    status.version() == null
                                            ? texts.noVersion()
                                            : texts.version().replace("<version>", status.version()),
                                    "<channel>",
                                    updateLabel(status.channel().name().toLowerCase(Locale.ROOT)),
                                    "<state>",
                                    updateLabel(status.state()),
                                    "<checked>",
                                    checked(status.lastCheck())
                            )
                    );
                    notices.print(sender);
                });

    }

    private @NotNull String displayStatus(final @NotNull String status) {

        return RAW_ERROR.matcher(status).find() ? unreachable : status;

    }

    private @NotNull String updateLabel(final @NotNull String key) {

        if (key.startsWith("api-version ")) {
            return texts.updateLabels().getOrDefault("api-version", "API <version>")
                    .replace("<version>", key.substring("api-version ".length()));
        }
        return texts.updateLabels().getOrDefault(key, key);

    }

    private @NotNull String checked(final @Nullable Instant instant) {

        if (instant == null) {
            return texts.notChecked();
        }
        final long minutes = Duration.between(instant, Instant.now()).toMinutes();
        return minutes < 1 ? texts.checkedNow() : texts.checkedAgo().replace("<minutes>", Long.toString(minutes));

    }

    private static void run(
            final ExecutableActionList<? super Audience> actions,
            final PlatformSender sender,
            final Map<String, String> placeholders
    ) {

        actions.run(sender, text -> {
            String replaced = text;
            for (final Map.Entry<String, String> placeholder : placeholders.entrySet()) {
                replaced = replaced.replace(placeholder.getKey(), placeholder.getValue());
            }
            return replaced;
        });

    }

}
