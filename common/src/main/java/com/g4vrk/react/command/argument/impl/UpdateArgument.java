package com.g4vrk.react.command.argument.impl;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.React;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import com.g4vrk.react.api.extension.meta.GitHubSource;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.command.argument.LocalArgument;
import com.g4vrk.react.command.builder.CommandBuilderFactory;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.extension.ExtensionManager;
import com.g4vrk.react.extension.descriptor.ExtensionDescriptor;
import com.g4vrk.react.extension.loader.LoadedExtension;
import com.g4vrk.react.update.UpdateCommand;
import com.g4vrk.react.update.UpdateResult;
import com.g4vrk.react.update.component.UpdateTargetScanner;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import net.kyori.adventure.audience.Audience;
import org.incendo.cloud.Command;
import org.incendo.cloud.parser.standard.StringParser;
import org.incendo.cloud.suggestion.Suggestion;
import org.incendo.cloud.suggestion.SuggestionProvider;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * {@code /react update [component]}: checks the plugin, the RCPs and the addons for updates now,
 * or only the one named. The check and the downloads run on the update thread, and the replies
 * go back through the scheduler.
 */
public final class UpdateArgument extends LocalArgument implements ReloadObserver<ActionsConfig> {

    private static final String COMPONENT = "component";
    private static final String PLUGIN = "plugin";

    private final CommandBuilderFactory builderFactory;
    private final ActionParser<Audience> actionParser;
    private final UpdateCommand command;
    private final ExtensionManager extensions;
    private final TaskScheduler<PlatformPlayer> scheduler;

    private volatile ExecutableActionList<? super Audience> busy;
    private volatile ExecutableActionList<? super Audience> unknown;
    private volatile ExecutableActionList<? super Audience> allCurrent;
    private volatile ExecutableActionList<? super Audience> current;
    private volatile ExecutableActionList<? super Audience> downloadedPlugin;
    private volatile ExecutableActionList<? super Audience> downloadedExtension;
    private volatile ExecutableActionList<? super Audience> rebooted;
    private volatile ExecutableActionList<? super Audience> rebootFailed;
    private volatile ExecutableActionList<? super Audience> failed;
    private volatile ActionsConfig.TextAction texts;

    public UpdateArgument(
            final @NotNull CommandBuilderFactory builderFactory,
            final @NotNull ActionParser<Audience> actionParser,
            final @NotNull ActionsConfig config,
            final @NotNull UpdateCommand command,
            final @NotNull ExtensionManager extensions,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler
    ) {

        this.builderFactory = builderFactory;
        this.actionParser = actionParser;
        this.command = command;
        this.extensions = extensions;
        this.scheduler = scheduler;
        this.onReload(config);

    }

    @Override
    public void onReload(
            final @NotNull ActionsConfig config
    ) {

        final ActionsConfig.Update update = config.update();
        this.busy = actionParser.parseAll(update.busy());
        this.unknown = actionParser.parseAll(update.unknown());
        this.allCurrent = actionParser.parseAll(update.allCurrent());
        this.current = actionParser.parseAll(update.current());
        this.downloadedPlugin = actionParser.parseAll(update.downloadedPlugin());
        this.downloadedExtension = actionParser.parseAll(update.downloadedExtension());
        this.rebooted = actionParser.parseAll(update.rebooted());
        this.rebootFailed = actionParser.parseAll(update.rebootFailed());
        this.failed = actionParser.parseAll(update.failed());
        this.texts = config.texts();

    }

    @Override
    public @NotNull Command.Builder<PlatformSender> build() {

        return builderFactory.create()
                .literal("update")
                .permission("react.command.update")
                .optional(COMPONENT, StringParser.stringParser(), suggestions())
                .handler(context -> run(context.sender(), context.getOrDefault(COMPONENT, null)));

    }

    /**
     * Names the plugin and the loaded RCPs and addons that take updates. It reads the extensions
     * already in memory, so a tab completion does no disk work.
     */
    private @NotNull SuggestionProvider<PlatformSender> suggestions() {

        return SuggestionProvider.blocking((context, input) -> {
            final Set<String> names = new LinkedHashSet<>();
            names.add(PLUGIN);
            for (final LoadedExtension extension : extensions.extensions()) {
                final ExtensionDescriptor descriptor = extension.descriptor();
                final GitHubSource source = UpdateTargetScanner.source(descriptor);
                if (source != null && source.updatable()) {
                    names.add(descriptor.name());
                }
            }
            final List<Suggestion> suggestions = new ArrayList<>(names.size());
            for (final String name : names) {
                suggestions.add(Suggestion.suggestion(name));
            }
            return suggestions;
        });

    }

    private void run(
            final @NotNull PlatformSender sender,
            final @Nullable String target
    ) {

        final Optional<CompletableFuture<List<UpdateResult>>> started = command.run(target);
        if (started.isEmpty()) {
            busy.run(sender);
            return;
        }
        started.get().whenComplete((results, failure) -> scheduler.schedule(() -> {
            if (failure != null) {
                React.INSTANCE.logger().error("Could not check for updates", failure);
                reply(sender, failed, target == null ? ExtensionManager.ALL : target, "", label("failed"));
                return;
            }
            if (results.isEmpty()) {
                if (target == null) {
                    allCurrent.run(sender);
                } else {
                    unknown.run(sender, text -> text.replace("<target>", target));
                }
                return;
            }
            for (final UpdateResult result : results) {
                reply(sender, result);
            }
        }, TickSchedule.instant()));

    }

    private void reply(
            final @NotNull PlatformSender sender,
            final @NotNull UpdateResult result
    ) {

        final String version = result.version() == null ? "" : result.version();
        final String reason = result.detail() == null ? "" : label(result.detail());
        final ExecutableActionList<? super Audience> actions = switch (result.outcome()) {
            case UP_TO_DATE -> current;
            case DOWNLOADED -> result.kind() == UpdateDownloadedEvent.Kind.PLUGIN
                    ? downloadedPlugin
                    : downloadedExtension;
            case REBOOTED -> rebooted;
            case REBOOT_FAILED -> rebootFailed;
            case FAILED -> failed;
        };
        reply(sender, actions, result.name(), version, reason);

    }

    private static void reply(
            final @NotNull PlatformSender sender,
            final @NotNull ExecutableActionList<? super Audience> actions,
            final @NotNull String name,
            final @NotNull String version,
            final @NotNull String reason
    ) {

        actions.run(sender, text -> text
                .replace("<name>", name)
                .replace("<version>", version)
                .replace("<reason>", reason));

    }

    private @NotNull String label(
            final @NotNull String state
    ) {

        if (state.startsWith("api-version ")) {
            return texts.updateLabels().getOrDefault("api-version", "API <version>")
                    .replace("<version>", state.substring("api-version ".length()));
        }
        return texts.updateLabels().getOrDefault(state, state);

    }

}
