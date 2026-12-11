package com.g4vrk.react.rcp;

import com.g4vrk.functionalActions.parser.ActionParser;
import com.g4vrk.functionalActions.parser.impl.SimpleActionParser;
import com.g4vrk.functionalActions.registry.ActionRegistry;
import com.g4vrk.functionalActions.registry.impl.SimpleActionRegistry;
import com.g4vrk.react.React;
import com.g4vrk.react.action.defaults.DefaultActionRegistry;
import com.g4vrk.react.api.channel.registry.BuiltinChannelRegistry;
import com.g4vrk.react.api.event.player.PlayerJoinEvent;
import com.g4vrk.react.api.platform.PlatformServer;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.command.CommandNoticePrinter;
import com.g4vrk.react.command.HelpActionRegistry;
import com.g4vrk.react.command.argument.impl.AlertsArgument;
import com.g4vrk.react.command.argument.impl.MonitorArgument;
import com.g4vrk.react.command.argument.impl.RCPListArgument;
import com.g4vrk.react.command.builder.CommandBuilderFactory;
import com.g4vrk.react.config.ConfigManager;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.event.SimpleEventDispatcher;
import com.g4vrk.react.extension.descriptor.ExtensionDescriptor;
import com.g4vrk.react.extension.descriptor.ExtensionKind;
import com.g4vrk.react.extension.environment.ExtensionContext;
import com.g4vrk.react.extension.environment.HostedRCPEnvironment;
import com.g4vrk.react.placeholder.registry.SimplePlaceholderRegistry;
import com.g4vrk.react.platform.ReactPlatform;
import com.g4vrk.react.platform.command.PlatformCommandBridge;
import com.g4vrk.react.platform.listener.CoreListenerCallback;
import com.g4vrk.react.platform.listener.PlatformListenerBridge;
import com.g4vrk.react.platform.listener.PlatformListenerScope;
import com.g4vrk.react.platform.update.PlatformUpdateSource;
import com.g4vrk.react.player.registry.PlayerRegistry;
import com.g4vrk.react.update.UpdateService;
import com.g4vrk.schedula.task.DummyTask;
import com.g4vrk.schedula.task.Task;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.g4vrk.text.LegacySerializerRegistry;
import io.leangen.geantyref.TypeToken;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.audience.MessageType;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.incendo.cloud.CloudCapability;
import org.incendo.cloud.CommandManager;
import org.incendo.cloud.component.CommandComponent;
import org.incendo.cloud.exception.InvalidSyntaxException;
import org.incendo.cloud.exception.NoPermissionException;
import org.incendo.cloud.exception.NoSuchCommandException;
import org.incendo.cloud.execution.ExecutionCoordinator;
import org.incendo.cloud.internal.CommandRegistrationHandler;
import org.incendo.cloud.key.CloudKey;
import org.incendo.cloud.parser.standard.StringParser;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies RCP command notice lifecycle, zero-allocation empty path, scheduled command output
 * ordering across Cloud handlers, platform defaults, and {@link PlayerJoinEvent} dispatch.
 */
final class RCPHostNoticeTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    @Test
    void returnsSharedEmptyListWhenNoNoticesAreSet(
            final @TempDir Path directory
    ) {

        final RCPHost host = new RCPHost(new PlayerRegistry());
        assertSame(List.of(), host.commandNotices());

        final HostedRCPEnvironment environment = environment(directory, host, "rcp-a");
        host.attach(environment);
        assertSame(List.of(), host.commandNotices());

        final Component notice = Component.text("Notice one");
        environment.commandNotice(notice);
        assertEquals(List.of(notice), host.commandNotices());

        environment.commandNotice(null);
        assertSame(List.of(), host.commandNotices());

        host.detach(environment);
        environment.close();

    }

    @Test
    void aggregatesMultipleEnvironmentsInOrderAndClearsOnClose(
            final @TempDir Path directory
    ) {

        final RCPHost host = new RCPHost(new PlayerRegistry());
        final HostedRCPEnvironment first = environment(directory, host, "rcp-first");
        final HostedRCPEnvironment second = environment(directory, host, "rcp-second");
        final HostedRCPEnvironment third = environment(directory, host, "rcp-third");

        host.attach(first);
        host.attach(second);
        host.attach(third);

        final Component firstNotice = Component.text("First");
        final Component thirdNotice = Component.text("Third");
        first.commandNotice(firstNotice);
        third.commandNotice(thirdNotice);

        final List<Component> collected = host.commandNotices();
        assertEquals(List.of(firstNotice, thirdNotice), collected);
        assertThrows(UnsupportedOperationException.class, () -> collected.add(Component.text("Extra")));

        first.close();
        assertNull(first.currentCommandNotice());
        assertEquals(List.of(thirdNotice), host.commandNotices());

        first.commandNotice(Component.text("After close"));
        assertNull(first.currentCommandNotice());
        assertEquals(List.of(thirdNotice), host.commandNotices());

        second.close();
        third.close();
        assertSame(List.of(), host.commandNotices());

    }

    @Test
    void printsNoticesToAudienceInOrderAndRespectsOfflinePlayers(
            final @TempDir Path directory
    ) {

        final RCPHost host = new RCPHost(new PlayerRegistry());
        final HostedRCPEnvironment first = environment(directory, host, "rcp-a");
        final HostedRCPEnvironment second = environment(directory, host, "rcp-b");
        host.attach(first);
        host.attach(second);

        final QueuingTaskScheduler scheduler = new QueuingTaskScheduler();
        final CommandNoticePrinter printer = new CommandNoticePrinter(host, scheduler);
        final List<Component> received = new ArrayList<>();
        final Audience capture = new Audience() {

            @Override
            public void sendMessage(
                    final @NotNull Identity source,
                    final @NotNull Component message,
                    final @NotNull MessageType type
            ) {

                received.add(message);

            }

        };

        printer.print(capture);
        assertEquals(List.of(), received);

        final Component one = Component.text("Notice A");
        final Component two = Component.text("Notice B");
        first.commandNotice(one);
        second.commandNotice(two);

        printer.print(capture);
        assertEquals(List.of(one, two), received);

        final RecordingPlayer offlinePlayer = new RecordingPlayer(UUID.randomUUID(), "Offline", false);
        printer.print(offlinePlayer);
        assertEquals(0, scheduler.queuedCount());
        assertEquals(List.of(), offlinePlayer.messages());

        first.close();
        second.close();

    }

    @Test
    void cloudCommandsPrintNoticesBelowOutputsForPlayersAndConsole(
            final @TempDir Path directory
    ) throws Exception {

        final ConfigManager configs = new ConfigManager(directory, "en", NOPLogger.NOP_LOGGER);
        configs.load();
        final ActionsConfig actions = configs.actions();

        final QueuingTaskScheduler scheduler = new QueuingTaskScheduler();
        final RecordingPlayer target = new RecordingPlayer(UUID.randomUUID(), "Target", true);
        final RecordingPlayer player = new RecordingPlayer(UUID.randomUUID(), "Moderator", true);
        final RecordingSender console = new RecordingSender("CONSOLE", true);

        final TestCommandBridge commandBridge = new TestCommandBridge(target);
        final TestReactPlatform platform = new TestReactPlatform(directory, scheduler, commandBridge);
        final ActionRegistry<Audience> actionRegistry = new SimpleActionRegistry<>(true);
        DefaultActionRegistry.register(
                actionRegistry,
                platform,
                scheduler,
                NOPLogger.NOP_LOGGER,
                text -> LegacySerializerRegistry.INSTANCE.universalSerializer().serialize(text),
                ";"
        );
        final ActionParser<Audience> parser = new SimpleActionParser<>(actionRegistry);

        final RCPHost host = new RCPHost(new PlayerRegistry());
        final HostedRCPEnvironment rcp = environment(directory, host, "example-rcp");
        host.attach(rcp);
        rcp.commandNotice(Component.text("RCP Notice Line 1"));

        final CommandNoticePrinter notices = new CommandNoticePrinter(host, scheduler);
        final CommandManager<PlatformSender> manager = commandBridge.manager();
        final CommandBuilderFactory builderFactory = new CommandBuilderFactory(
                manager,
                "react",
                "react.command",
                "React command",
                new String[]{"ac"}
        );
        final HelpActionRegistry help = new HelpActionRegistry(parser, actions, notices);
        final AlertsArgument alerts = new AlertsArgument(builderFactory, commandBridge, parser, actions, notices);
        final MonitorArgument monitor = new MonitorArgument(builderFactory, commandBridge, parser, actions, notices);
        try (UpdateService updates = new UpdateService(
                directory,
                "en",
                NOPLogger.NOP_LOGGER,
                new UpdateService.Plugin(null, directory.resolve("update"), "react", "2.0.0", "test"),
                configs::main,
                event -> {
                }
        )) {
            final RCPListArgument rcps = new RCPListArgument(builderFactory, parser, actions, host, updates, notices);
            manager.command(builderFactory.create().handler(context -> help.root(context.sender())));
            manager.command(builderFactory.create().literal("help").handler(context -> help.root(context.sender())));
            manager.exceptionController()
                    .registerHandler(NoPermissionException.class, context -> help.noPermission(context.context().sender()))
                    .registerHandler(InvalidSyntaxException.class, context -> help.unknownCommand(context.context().sender()))
                    .registerHandler(NoSuchCommandException.class, context -> help.unknownCommand(context.context().sender()));
            alerts.builds().forEach(manager::command);
            monitor.builds().forEach(manager::command);
            rcps.builds().forEach(manager::command);

            try {
                for (final String commandLine : List.of(
                        "react",
                        "react help",
                        "react alerts",
                        "react alerts Target",
                        "react monitor",
                        "react monitor Target",
                        "react verbose",
                        "react rcps"
                )) {
                    player.clear();
                    manager.commandExecutor().executeCommand(player, commandLine).join();
                    assertTrue(scheduler.queuedCount() > 0, "Expected scheduled entity messages for " + commandLine);
                    assertEquals(List.of(), player.messages(), "Notice must wait until scheduled output tick for " + commandLine);
                    scheduler.flush();
                    final List<String> lines = player.messages();
                    assertTrue(lines.size() >= 2, "Expected output + notice for " + commandLine + ", got " + lines);
                    assertEquals("RCP Notice Line 1", lines.get(lines.size() - 1), "Notice must appear last for " + commandLine);

                    console.clear();
                    manager.commandExecutor().executeCommand(console, commandLine).join();
                    final List<String> consoleLines = console.messages();
                    assertTrue(consoleLines.size() >= 2, "Expected console output + notice for " + commandLine);
                    assertEquals("RCP Notice Line 1", consoleLines.get(consoleLines.size() - 1));
                }

                player.clear();
                final CompletionException unknown = assertThrows(
                        CompletionException.class,
                        () -> manager.commandExecutor().executeCommand(player, "react nonexistent").join()
                );
                assertTrue(unknown.getCause() instanceof InvalidSyntaxException);
                scheduler.flush();
                assertFalse(player.messages().contains("RCP Notice Line 1"));

                final RecordingSender unpermitted = new RecordingSender("NoPerm", false);
                final CompletionException failure = assertThrows(
                        CompletionException.class,
                        () -> manager.commandExecutor().executeCommand(unpermitted, "react").join()
                );
                assertTrue(failure.getCause() instanceof NoPermissionException);
                assertFalse(unpermitted.messages().isEmpty());
                assertFalse(unpermitted.messages().contains("RCP Notice Line 1"));
            } finally {
                BuiltinChannelRegistry.ALERTS.clear();
                BuiltinChannelRegistry.MONITOR.clear();
                rcp.close();
            }
        }

    }

    @Test
    void validatesAndDispatchesPlayerJoinEventAndExposesSafeCoreDefaults(
            final @TempDir Path directory
    ) {

        assertThrows(NullPointerException.class, () -> new PlayerJoinEvent(null));

        assertEquals("en", React.INSTANCE.languageCode());
        assertNull(React.INSTANCE.originToken());

        final ReactPlatform platform = new TestReactPlatform(directory, new QueuingTaskScheduler(), new TestCommandBridge(null));
        assertEquals("en", platform.language());
        assertNull(platform.originToken());
        assertEquals(Audience.empty(), new TestPlatformServer(directory).console());

        final RecordingPlayer player = new RecordingPlayer(UUID.randomUUID(), "Steve", true);
        final SimpleEventDispatcher dispatcher = new SimpleEventDispatcher(NOPLogger.NOP_LOGGER);
        final AtomicReference<PlayerJoinEvent> seen = new AtomicReference<>();
        dispatcher.subscribe(PlayerJoinEvent.class, seen::set);
        dispatcher.post(new PlayerJoinEvent(player));
        assertSame(player, seen.get().player());

    }

    private static @NotNull HostedRCPEnvironment environment(
            final @NotNull Path directory,
            final @NotNull RCPHost host,
            final @NotNull String name
    ) {

        final ExtensionContext context = new ExtensionContext(
                new TestPlatformServer(directory),
                directory,
                NOPLogger.NOP_LOGGER,
                null,
                new SimpleEventDispatcher(NOPLogger.NOP_LOGGER),
                new SimplePlaceholderRegistry(NOPLogger.NOP_LOGGER),
                null,
                null,
                new TestCommandBridge(null),
                new TestListenerBridge(),
                new PlayerRegistry(),
                host,
                null,
                null
        );
        final ExtensionDescriptor descriptor = new ExtensionDescriptor(
                ExtensionKind.RCP,
                directory.resolve(name + ".jar"),
                name,
                "1.0.0",
                "example.Main",
                2,
                null,
                null,
                null,
                null
        );
        return new HostedRCPEnvironment(context, descriptor, directory.resolve(name), RCPHostNoticeTest.class.getClassLoader());

    }

    private static final class QueuingTaskScheduler implements TaskScheduler<PlatformPlayer> {

        private final List<Runnable> queue = new ArrayList<>();

        private int queuedCount() {

            return queue.size();

        }

        private void flush() {

            while (!queue.isEmpty()) {
                final List<Runnable> batch = new ArrayList<>(queue);
                queue.clear();
                for (final Runnable task : batch) {
                    task.run();
                }
            }

        }

        @Override
        public @NotNull Task schedule(
                final @NotNull Runnable runnable,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(runnable);
            return DummyTask.get();

        }

        @Override
        public @NotNull Task schedule(
                final @NotNull Consumer<Task> consumer,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(() -> consumer.accept(DummyTask.get()));
            return DummyTask.get();

        }

        @Override
        public @NotNull Task scheduleAsync(
                final @NotNull Runnable runnable,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(runnable);
            return DummyTask.get();

        }

        @Override
        public @NotNull Task scheduleAsync(
                final @NotNull Consumer<Task> consumer,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(() -> consumer.accept(DummyTask.get()));
            return DummyTask.get();

        }

        @Override
        public @NotNull Task scheduleEntity(
                final @NotNull PlatformPlayer entity,
                final @NotNull Runnable runnable,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(runnable);
            return DummyTask.get();

        }

        @Override
        public @NotNull Task scheduleEntity(
                final @NotNull PlatformPlayer entity,
                final @NotNull Consumer<Task> consumer,
                final @NotNull TickSchedule tickSchedule
        ) {

            queue.add(() -> consumer.accept(DummyTask.get()));
            return DummyTask.get();

        }

    }

    private static class RecordingSender implements PlatformSender {

        private final String name;
        private final boolean permitted;
        private final List<String> messages = new ArrayList<>();

        private RecordingSender(
                final @NotNull String name,
                final boolean permitted
        ) {

            this.name = name;
            this.permitted = permitted;

        }

        @Override
        public @NotNull String name() {

            return name;

        }

        @Override
        public boolean hasPermission(
                final @NotNull String permission
        ) {

            return permitted;

        }

        @Override
        public @NotNull Object handle() {

            return this;

        }

        @Override
        public void sendMessage(
                final @NotNull Identity source,
                final @NotNull Component message,
                final @NotNull MessageType type
        ) {

            messages.add(PLAIN.serialize(message));

        }

        @NotNull List<String> messages() {

            return List.copyOf(messages);

        }

        void clear() {

            messages.clear();

        }

    }

    private static final class RecordingPlayer extends RecordingSender implements PlatformPlayer {

        private final UUID uniqueId;
        private final boolean online;

        private RecordingPlayer(
                final @NotNull UUID uniqueId,
                final @NotNull String name,
                final boolean online
        ) {

            super(name, true);
            this.uniqueId = uniqueId;
            this.online = online;

        }

        @Override
        public @NotNull UUID uniqueId() {

            return uniqueId;

        }

        @Override
        public int entityId() {

            return 1;

        }

        @Override
        public boolean online() {

            return online;

        }

    }

    private static class TestPlatformServer implements PlatformServer {

        private final Path dataDirectory;

        private TestPlatformServer(
                final @NotNull Path dataDirectory
        ) {

            this.dataDirectory = dataDirectory;

        }

        @Override
        public @NotNull String platformName() {

            return "test";

        }

        @Override
        public @NotNull String pluginName() {

            return "React";

        }

        @Override
        public @NotNull String pluginVersion() {

            return "2.0.0";

        }

        @Override
        public boolean enabled() {

            return true;

        }

        @Override
        public @NotNull Path dataDirectory() {

            return dataDirectory;

        }

        @Override
        public @NotNull Object pluginHandle() {

            return this;

        }

        @Override
        public void dispatchConsoleCommand(
                final @NotNull String command
        ) {

        }

        @Override
        public @Nullable PlatformPlayer player(
                final @NotNull UUID uniqueId
        ) {

            return null;

        }

        @Override
        public @Nullable PlatformPlayer player(
                final @NotNull String name
        ) {

            return null;

        }

        @Override
        public @NotNull Collection<? extends PlatformPlayer> onlinePlayers() {

            return List.of();

        }

    }

    private static final class TestReactPlatform extends TestPlatformServer implements ReactPlatform {

        private final TaskScheduler<PlatformPlayer> scheduler;
        private final PlatformCommandBridge commandBridge;

        private TestReactPlatform(
                final @NotNull Path dataDirectory,
                final @NotNull TaskScheduler<PlatformPlayer> scheduler,
                final @NotNull PlatformCommandBridge commandBridge
        ) {

            super(dataDirectory);
            this.scheduler = scheduler;
            this.commandBridge = commandBridge;

        }

        @Override
        public @NotNull TaskScheduler<PlatformPlayer> createScheduler() {

            return scheduler;

        }

        @Override
        public void disableSelf() {

        }

        @Override
        public @NotNull PlatformCommandBridge createCommands(
                final @NotNull TaskScheduler<PlatformPlayer> scheduler
        ) {

            return commandBridge;

        }

        @Override
        public @NotNull PlatformListenerBridge createListeners(
                final @NotNull Logger logger
        ) {

            return new TestListenerBridge();

        }

        @Override
        public @NotNull PlatformUpdateSource updateSource(
                final @NotNull Logger logger
        ) {

            return new PlatformUpdateSource(null, dataDirectory().resolve("update"), "react-test", "2.0.0");

        }

    }

    private static final class TestCommandBridge implements PlatformCommandBridge {

        private final CommandManager<PlatformSender> manager = new TestCommandManager();
        private final @Nullable PlatformPlayer targetPlayer;

        private TestCommandBridge(
                final @Nullable PlatformPlayer targetPlayer
        ) {

            this.targetPlayer = targetPlayer;

        }

        @Override
        public @NotNull CommandManager<PlatformSender> manager() {

            return manager;

        }

        @Override
        public void runTreeMutation(
                final @NotNull Runnable mutation
        ) {

            mutation.run();

        }

        @Override
        public CommandComponent.@NotNull Builder<PlatformSender, PlatformPlayer> singlePlayerArgument(
                final @NotNull CloudKey<PlatformPlayer> key,
                final boolean required
        ) {

            throw new UnsupportedOperationException();

        }

        @Override
        public CommandComponent.@NotNull Builder<PlatformSender, Collection<PlatformPlayer>> multiplePlayersArgument(
                final @NotNull CloudKey<Collection<PlatformPlayer>> key,
                final boolean required
        ) {

            final var parser = StringParser.<PlatformSender>stringParser().mapSuccess(
                    new TypeToken<Collection<PlatformPlayer>>() {},
                    (context, input) -> {
                        if (targetPlayer != null && targetPlayer.name().equals(input)) {
                            return CompletableFuture.completedFuture(List.of(targetPlayer));
                        }
                        throw new IllegalArgumentException("Unknown player: " + input);
                    }
            );
            return CommandComponent.<PlatformSender, Collection<PlatformPlayer>>builder()
                    .key(key)
                    .parser(parser)
                    .required(required);

        }

    }

    private static final class TestCommandManager extends CommandManager<PlatformSender> {

        private TestCommandManager() {

            super(ExecutionCoordinator.simpleCoordinator(), CommandRegistrationHandler.nullCommandRegistrationHandler());
            registerCapability(CloudCapability.StandardCapabilities.ROOT_COMMAND_DELETION);

        }

        @Override
        public boolean hasPermission(
                final PlatformSender sender,
                final String permission
        ) {

            return sender.hasPermission(permission);

        }

    }

    private static final class TestListenerBridge implements PlatformListenerBridge {

        @Override
        public void registerCore(
                final @NotNull CoreListenerCallback callbacks
        ) {

        }

        @Override
        public void unregisterCore() {

        }

        @Override
        public @NotNull PlatformListenerScope createExtensionScope(
                final @NotNull Logger logger
        ) {

            return new PlatformListenerScope() {

                @Override
                public void register(
                        final @NotNull Object listener
                ) {

                }

                @Override
                public void unregister(
                        final @NotNull Object listener
                ) {

                }

                @Override
                public void close() {

                }

            };

        }

    }

}
