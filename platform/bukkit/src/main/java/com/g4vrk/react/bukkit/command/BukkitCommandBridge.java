package com.g4vrk.react.bukkit.command;

import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.g4vrk.react.bukkit.sender.BukkitPlatformPlayer;
import com.g4vrk.react.bukkit.sender.BukkitPlatformSender;
import com.g4vrk.react.platform.command.PlatformCommandBridge;
import io.leangen.geantyref.TypeToken;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.incendo.cloud.Command;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.SenderMapper;
import org.incendo.cloud.bukkit.CloudBukkitCapabilities;
import org.incendo.cloud.bukkit.data.MultiplePlayerSelector;
import org.incendo.cloud.bukkit.data.SinglePlayerSelector;
import org.incendo.cloud.bukkit.parser.selector.MultiplePlayerSelectorParser;
import org.incendo.cloud.bukkit.parser.selector.SinglePlayerSelectorParser;
import org.incendo.cloud.component.CommandComponent;
import org.incendo.cloud.execution.ExecutionCoordinator;
import org.incendo.cloud.key.CloudKey;
import org.incendo.cloud.internal.CommandRegistrationHandler;
import org.incendo.cloud.paper.LegacyPaperCommandManager;
import org.incendo.cloud.parser.ArgumentParseResult;
import org.incendo.cloud.parser.ParserDescriptor;
import org.incendo.cloud.setting.ManagerSetting;
import org.incendo.cloud.suggestion.Suggestion;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Bukkit/Paper Cloud command manager adapter supporting native Brigadier selectors and
 * post-startup command tree refreshes.
 */
public final class BukkitCommandBridge implements PlatformCommandBridge {

    private final Plugin plugin;
    private final TaskScheduler<PlatformPlayer> scheduler;
    private final CommandManager<PlatformSender> manager;
    private final BukkitCommandTreeRefresh treeRefresh;
    private final CommandSendDrain sendDrain;
    private final SilentCommandInsert silentInsert;
    private final CountDownLatch serverTicking = new CountDownLatch(1);

    public BukkitCommandBridge(
            final @NotNull Plugin plugin,
            final @NotNull TaskScheduler<PlatformPlayer> scheduler
    ) {

        this.plugin = plugin;
        this.scheduler = scheduler;
        final ExecutionCoordinator<PlatformSender> coordinator = ExecutionCoordinator.<PlatformSender>builder()
                .parsingExecutor(this::withCommandLock)
                .suggestionsExecutor(this::withCommandLock)
                .build();
        /*
         * Paper 1.20.6+ gets real Brigadier literals through Cloud's lifecycle-based manager;
         * older servers use the Bukkit command manager.
         */
        final CommandManager<PlatformSender> modern = ModernPaperCommandManager.create(plugin, coordinator);
        final ReloadableCommandManager legacy = modern != null
                ? null
                : new ReloadableCommandManager(
                        plugin,
                        coordinator,
                        SenderMapper.create(
                                BukkitPlatformSender::wrap,
                                sender -> (CommandSender) sender.handle()
                        )
                );
        this.manager = modern != null ? modern : legacy;
        /*
         * Addons and RCPs register and delete their commands after the server has started.
         */
        this.manager.settings().set(ManagerSetting.ALLOW_UNSAFE_REGISTRATION, true);
        this.sendDrain = CommandSendDrain.create(plugin, modern != null);
        this.silentInsert = SilentCommandInsert.create(plugin, manager, sendDrain, modern != null);
        this.treeRefresh = new BukkitCommandTreeRefresh(plugin, manager, scheduler, sendDrain, silentInsert, modern != null);
        if (legacy != null) {
            this.registerCompletions(legacy);
        }
        scheduler.schedule(this.serverTicking::countDown, TickSchedule.instant());

    }

    @Override
    public @NotNull CommandManager<PlatformSender> manager() {

        return manager;

    }

    @Override
    public CommandComponent.@NotNull Builder<PlatformSender, PlatformPlayer> singlePlayerArgument(
            final @NotNull CloudKey<PlatformPlayer> key,
            final boolean required
    ) {

        final ParserDescriptor<PlatformSender, SinglePlayerSelector> nativeParser = SinglePlayerSelectorParser.singlePlayerSelectorParser();
        final ParserDescriptor<PlatformSender, PlatformPlayer> mapped = nativeParser.mapSuccess(
                PlatformPlayer.class,
                (context, selector) -> CompletableFuture.completedFuture(new BukkitPlatformPlayer(selector.single()))
        );
        return CommandComponent.<PlatformSender, PlatformPlayer>builder()
                .key(key)
                .parser(mapped)
                .required(required);

    }

    @Override
    public CommandComponent.@NotNull Builder<PlatformSender, Collection<PlatformPlayer>> multiplePlayersArgument(
            final @NotNull CloudKey<Collection<PlatformPlayer>> key,
            final boolean required
    ) {

        final ParserDescriptor<PlatformSender, MultiplePlayerSelector> nativeParser = MultiplePlayerSelectorParser.multiplePlayerSelectorParser(false);
        final ParserDescriptor<PlatformSender, Collection<PlatformPlayer>> mapped = nativeParser.mapSuccess(
                new TypeToken<Collection<PlatformPlayer>>() {},
                (context, selector) -> {
                    final Collection<Player> values = selector.values();
                    final List<PlatformPlayer> wrapped = new ArrayList<>(values.size());
                    for (final Player player : values) {
                        wrapped.add(new BukkitPlatformPlayer(player));
                    }
                    return CompletableFuture.completedFuture(wrapped);
                }
        );
        return CommandComponent.<PlatformSender, Collection<PlatformPlayer>>builder()
                .key(key)
                .parser(mapped)
                .required(required)
                .preprocessor((context, input) -> allowedSelector(input.remainingInput().stripLeading())
                        ? ArgumentParseResult.success(true)
                        : ArgumentParseResult.failure(new IllegalArgumentException("Expected a player selector")))
                .suggestionProvider((context, input) -> nativeParser.parser().suggestionProvider()
                        .suggestionsFuture(context, input)
                        .thenApply(suggestions -> {
                            final List<Suggestion> players = new ArrayList<>();
                            for (final Suggestion suggestion : suggestions) {
                                if (allowedSelector(suggestion.suggestion())) {
                                    players.add(suggestion);
                                }
                            }
                            return players;
                        }));

    }

    @Override
    public void onCommandsChanged(
            final @NotNull String rootLabel
    ) {

        this.treeRefresh.accept(rootLabel);

    }

    @Override
    public void beforeTreeMutation() {

        this.sendDrain.await();

    }

    @Override
    public void insertCommand(
            final @NotNull Command<PlatformSender> command
    ) {

        this.silentInsert.insert(command);

    }

    @Override
    public void runTreeMutation(
            final @NotNull Runnable mutation
    ) {

        if (!this.plugin.isEnabled() || Bukkit.isPrimaryThread()) {
            mutation.run();
            return;
        }
        final FutureTask<Void> task = new FutureTask<>(mutation, null);
        try {
            this.scheduler.schedule(task, TickSchedule.instant());
        } catch (final IllegalPluginAccessException stopped) {
            if (!this.plugin.isEnabled()) {
                mutation.run();
                return;
            }
            throw stopped;
        }
        try {
            this.awaitServerThread(task);
        } catch (final InterruptedException interrupted) {
            task.cancel(false);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while mutating command tree", interrupted);
        } catch (final ExecutionException failure) {
            if (failure.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Command tree mutation failed", failure.getCause());
        } catch (final TimeoutException timeout) {
            task.cancel(false);
            throw new IllegalStateException("Timed out waiting for server thread command tree mutation", timeout);
        }

    }

    private void awaitServerThread(
            final @NotNull FutureTask<Void> task
    ) throws InterruptedException, ExecutionException, TimeoutException {

        /*
         * Scheduled tasks do not run until every plugin has enabled, so the time a server
         * spends starting must not count against the mutation timeout.
         */
        boolean ticking = false;
        while (!ticking && this.plugin.isEnabled()) {
            ticking = this.serverTicking.await(1L, TimeUnit.SECONDS);
        }
        task.get(10L, TimeUnit.SECONDS);

    }

    private void withCommandLock(
            final @NotNull Runnable task
    ) {

        synchronized (this.manager) {
            task.run();
        }

    }

    private void registerCompletions(
            final @NotNull ReloadableCommandManager legacy
    ) {

        if (BukkitCommandTreeRefresh.hasMirroredDispatcher(plugin.getServer())) {
            legacy.keepBukkitRoots();
            if (legacy.hasCapability(CloudBukkitCapabilities.ASYNCHRONOUS_COMPLETION)) {
                legacy.registerAsynchronousCompletions();
            }
        } else if (legacy.hasCapability(CloudBukkitCapabilities.NATIVE_BRIGADIER)) {
            legacy.registerBrigadier();
            legacy.brigadierManager().setNativeSuggestions(
                    new TypeToken<MultiplePlayerSelectorParser<PlatformSender>>() {},
                    false
            );
        } else if (legacy.hasCapability(CloudBukkitCapabilities.ASYNCHRONOUS_COMPLETION)) {
            legacy.registerAsynchronousCompletions();
        }

    }

    private static final class ReloadableCommandManager extends LegacyPaperCommandManager<PlatformSender> {

        ReloadableCommandManager(
                final Plugin plugin,
                final ExecutionCoordinator<PlatformSender> coordinator,
                final SenderMapper<CommandSender, PlatformSender> mapper
        ) {

            super(plugin, coordinator, mapper);
        }

        private CommandRegistrationHandler<PlatformSender> original;

        /**
         * Cloud's async suggestion listener casts this to {@code BukkitPluginRegistrationHandler},
         * so expose the original handler even after the wrapper has been installed internally.
         */
        @Override
        public @NotNull CommandRegistrationHandler<PlatformSender> commandRegistrationHandler() {

            return original != null ? original : super.commandRegistrationHandler();

        }

        void keepBukkitRoots() {

            final CommandRegistrationHandler<PlatformSender> bukkit = commandRegistrationHandler();
            this.original = bukkit;
            final Set<String> roots = new HashSet<>();
            /*
             * Paper reads Brigadier roots asynchronously. Keep the Bukkit command adapters in
             * place and replace only their Cloud handlers when an extension is rebooted.
             */
            commandRegistrationHandler(command -> {
                final String label = command.rootComponent().name();
                if (roots.contains(label)) {
                    return true;
                }
                if (!bukkit.registerCommand(command)) {
                    return false;
                }
                roots.add(label);
                return true;
            });
        }

    }

    private static boolean allowedSelector(
            final @NotNull String token
    ) {

        return token.length() < 2 || token.charAt(0) != '@' || "aprs".indexOf(token.charAt(1)) >= 0;

    }

}
