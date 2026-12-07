package com.g4vrk.react.command.argument.impl;

import com.g4vrk.functionalActions.list.ExecutableActionList;
import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.react.React;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.react.command.argument.LocalArgument;
import com.g4vrk.react.command.builder.CommandBuilderFactory;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.extension.ExtensionManager;
import com.g4vrk.react.platform.reboot.PluginRebootMessage;
import com.g4vrk.react.platform.reboot.PreparedPluginReboot;
import com.g4vrk.react.platform.ReactPlatform;
import com.g4vrk.text.LegacySerializerRegistry;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.incendo.cloud.Command;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * {@code /react reboot}: reboots React (when supported by the active platform) or extensions.
 */
public final class RebootArgument extends LocalArgument implements ReloadObserver<ActionsConfig> {

    private static final List<String> GROUPS = List.of(ExtensionManager.ALL, ExtensionManager.RCP, ExtensionManager.ADDONS);

    private final Set<String> registered = ConcurrentHashMap.newKeySet();
    private final CommandBuilderFactory builderFactory;
    private final ReactPlatform platform;
    private final ActionParser<Audience> actionParser;
    private final ExtensionManager extensions;
    private final TaskScheduler<PlatformPlayer> scheduler;

    private volatile ExecutableActionList<? super Audience> starting;
    private volatile ExecutableActionList<? super Audience> cancelled;
    private volatile ExecutableActionList<? super Audience> extensionsStarting;
    private volatile ExecutableActionList<? super Audience> extensionsDone;
    private volatile ExecutableActionList<? super Audience> extensionsUnknown;
    private volatile PluginRebootMessage messages;
    private volatile Consumer<Command.Builder<PlatformSender>> registrar;
    private volatile Runnable refresh;

    public RebootArgument(
            final @NotNull CommandBuilderFactory builderFactory,
            final @NotNull ReactPlatform platform,
            final @NotNull ActionParser<Audience> actionParser,
            final @NotNull ActionsConfig config,
            final @NotNull ExtensionManager extensions,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler
    ) {

        this.builderFactory = builderFactory;
        this.platform = platform;
        this.actionParser = actionParser;
        this.extensions = extensions;
        this.scheduler = scheduler;
        this.onReload(config);

    }

    @Override
    public void onReload(
            final @NotNull ActionsConfig config
    ) {

        final ActionsConfig.Reboot reboot = config.reboot();
        this.starting = actionParser.parseAll(reboot.starting());
        this.cancelled = actionParser.parseAll(reboot.cancelled());
        this.extensionsStarting = actionParser.parseAll(reboot.extensionsStarting());
        this.extensionsDone = actionParser.parseAll(reboot.extensionsDone());
        this.extensionsUnknown = actionParser.parseAll(reboot.extensionsUnknown());
        /*
         * Sent after the class loader closed: turned into plain legacy strings now.
         */
        this.messages = new PluginRebootMessage(
                legacy(reboot.unloaded()),
                legacy(reboot.loaded()),
                legacy(reboot.failed())
        );

    }

    @Override
    public @NotNull Command.Builder<PlatformSender> build() {

        return root().handler(context -> rebootPlugin(context.sender()));

    }

    /**
     * Gives {@code /react reboot}, a literal for every group target and a single-word extension name.
     * The group targets are literals so that the client colors each node apart.
     *
     * @return the builders
     */
    @Override
    public @NotNull List<Command.Builder<PlatformSender>> builds() {

        final List<Command.Builder<PlatformSender>> builds = new ArrayList<>(GROUPS.size() + 2);
        builds.add(build());
        for (final String group : GROUPS) {
            builds.add(root()
                    .literal(group)
                    .handler(context -> rebootExtensions(context.sender(), group)));
        }
        return builds;

    }

    /**
     * Sets how late literals are registered and how the client tree is refreshed.
     *
     * @param registrar registers one more {@code /react reboot <name>} builder
     * @param refresh re-sends the command tree to players
     */
    public void bind(
            final @NotNull Consumer<Command.Builder<PlatformSender>> registrar,
            final @NotNull Runnable refresh
    ) {

        this.registrar = registrar;
        this.refresh = refresh;

    }

    /**
     * Registers a literal for every loaded extension name not seen yet, so an unknown name is a
     * red literal on the client. Called after extensions start and after each extension reboot.
     *
     */
    public void syncTargets() {

        final Consumer<Command.Builder<PlatformSender>> registrar = this.registrar;
        final Runnable refresh = this.refresh;
        if (registrar == null || refresh == null) {
            return;
        }
        boolean added = false;
        for (final String candidate : extensions.targets()) {
            final String key = candidate.toLowerCase(Locale.ROOT);
            if (GROUPS.contains(key) || !registered.add(key)) {
                continue;
            }
            registrar.accept(root()
                    .literal(candidate)
                    .handler(context -> rebootExtensions(context.sender(), candidate)));
            added = true;
        }
        if (added) {
            refresh.run();
        }

    }

    private @NotNull Command.Builder<PlatformSender> root() {

        return builderFactory.create()
                .literal("reboot")
                .permission("react.command.reboot");

    }

    private void rebootPlugin(
            final @NotNull PlatformSender sender
    ) {

        /*
         * Jar lookup and version reading scan the plugins directory: keep that off the server thread.
         * Only the unload and load itself is scheduled back by the platform.
         */
        CompletableFuture.runAsync(() -> {
            final PreparedPluginReboot reboot;
            try {
                reboot = platform.preparePluginReboot(sender, messages);
            } catch (final IllegalStateException refused) {
                React.INSTANCE.logger().warn("React reboot refused: {}", refused.getMessage());
                final String reason = String.valueOf(refused.getMessage());
                cancelled.run(sender, text -> text.replace("<reason>", reason));
                return;
            }
            starting.run(
                    sender,
                    text -> text
                            .replace("<jar>", reboot.artifactName())
                            .replace("<version>", reboot.newVersion())
            );
            reboot.schedule();
        });

    }

    private void rebootExtensions(
            final @NotNull PlatformSender sender,
            final @NotNull String target
    ) {

        boolean known = false;
        for (final String candidate : extensions.targets()) {
            if (candidate.equalsIgnoreCase(target)) {
                known = true;
                break;
            }
        }
        if (!known) {
            extensionsUnknown.run(sender, text -> text.replace("<target>", target));
            return;
        }
        extensionsStarting.run(sender, text -> text.replace("<target>", target));
        extensions.reboot(target).whenComplete((result, failure) -> {
            scheduler.schedule(() -> {
                syncTargets();
                if (failure != null) {
                    React.INSTANCE.logger().error("Could not reboot '{}'", target, failure);
                    return;
                }
                if (result.empty()) {
                    extensionsUnknown.run(sender, text -> text.replace("<target>", target));
                    return;
                }
                extensionsDone.run(
                        sender,
                        text -> text
                                .replace("<loaded>", names(result.loaded()))
                                .replace("<unloaded>", names(result.unloaded()))
                                .replace("<failed>", names(result.failed()))
                );
            }, TickSchedule.instant());
        });

    }

    private static @NotNull String names(
            final @NotNull List<String> names
    ) {

        return names.isEmpty() ? "-" : String.join(", ", names);

    }

    private static String legacy(
            final String text
    ) {

        return LegacyComponentSerializer.legacySection()
                .serialize(LegacySerializerRegistry.INSTANCE.universalSerializer().serialize(text));

    }

}
