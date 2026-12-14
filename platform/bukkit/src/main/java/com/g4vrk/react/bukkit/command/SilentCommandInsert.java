package com.g4vrk.react.bukkit.command;

import com.g4vrk.react.api.platform.sender.PlatformSender;
import org.bukkit.plugin.Plugin;
import org.incendo.cloud.Command;
import org.incendo.cloud.CommandManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.Set;
import java.util.logging.Level;

/**
 * Inserts commands into Cloud's tree without Cloud's Paper handler touching the Brigadier
 * dispatcher or re-sending the command tree to every player.
 *
 * <p>Cloud's {@code ModernPaperBrigadier} calls {@code updateCommands()} for every online player
 * after each command it registers, and every insert registers all leaves it has not registered
 * yet, so rebuilding one root sent the tree once per subcommand. While its {@code commands}
 * registrar is {@code null} the handler only records the command. {@link BukkitCommandTreeRefresh}
 * then re-registers each changed root once per tick and calls {@link #forget(String)} first, so the
 * recorded commands do not hide the root from the real registration.</p>
 */
final class SilentCommandInsert {

    private static final String HANDLER_TYPE = "org.incendo.cloud.paper.ModernPaperBrigadier";

    private final CommandManager<PlatformSender> manager;
    private final CommandSendDrain sendDrain;
    private final @Nullable Field commands;
    private final @Nullable Field registered;

    private SilentCommandInsert(
            final @NotNull CommandManager<PlatformSender> manager,
            final @NotNull CommandSendDrain sendDrain,
            final @Nullable Field commands,
            final @Nullable Field registered
    ) {

        this.manager = manager;
        this.sendDrain = sendDrain;
        this.commands = commands;
        this.registered = registered;

    }

    /**
     * Resolves the internals of Cloud's Paper handler once.
     *
     * @param plugin     the owning plugin
     * @param manager    the command manager
     * @param sendDrain  the drain used when inserts cannot be silent
     * @param nativeTree whether the server uses the native Brigadier tree
     * @return the inserter, which falls back to plain inserts when the internals are unavailable
     */
    static @NotNull SilentCommandInsert create(
            final @NotNull Plugin plugin,
            final @NotNull CommandManager<PlatformSender> manager,
            final @NotNull CommandSendDrain sendDrain,
            final boolean nativeTree
    ) {

        if (!nativeTree) {
            return new SilentCommandInsert(manager, sendDrain, null, null);
        }
        final Class<?> handlerType = manager.commandRegistrationHandler().getClass();
        if (!HANDLER_TYPE.equals(handlerType.getName())) {
            return new SilentCommandInsert(manager, sendDrain, null, null);
        }
        try {
            final Field commands = handlerType.getDeclaredField("commands");
            final Field registered = handlerType.getDeclaredField("registeredCommands");
            commands.setAccessible(true);
            registered.setAccessible(true);
            return new SilentCommandInsert(manager, sendDrain, commands, registered);
        } catch (final ReflectiveOperationException | RuntimeException failure) {
            plugin.getLogger().log(Level.WARNING, "Cloud's Paper handler changed, command tree is re-sent per command", failure);
            return new SilentCommandInsert(manager, sendDrain, null, null);
        }

    }

    /**
     * Inserts the command into Cloud's tree. The caller must refresh its root afterwards and hold
     * the manager lock on the server thread.
     *
     * @param command the command to insert
     */
    void insert(
            final @NotNull Command<PlatformSender> command
    ) {

        final Object handler = manager.commandRegistrationHandler();
        final Field field = commands;
        if (field == null) {
            sendDrain.await();
            manager.command(command);
            return;
        }
        final Object registrar = read(field, handler);
        if (registrar == null) {
            manager.command(command);
            return;
        }
        write(field, handler, null);
        try {
            manager.command(command);
        } finally {
            write(field, handler, registrar);
        }

    }

    /**
     * Drops the commands of {@code label} that were recorded by silent inserts, so the next
     * registration of the root reaches the dispatcher.
     *
     * @param label the root label
     */
    void forget(
            final @NotNull String label
    ) {

        final Field field = registered;
        if (field == null) {
            return;
        }
        final Set<?> recorded = (Set<?>) read(field, manager.commandRegistrationHandler());
        if (recorded == null) {
            return;
        }
        recorded.removeIf(command -> command instanceof Command<?> cloud && cloud.rootComponent().name().equals(label));

    }

    private static @Nullable Object read(
            final @NotNull Field field,
            final @NotNull Object owner
    ) {

        try {
            return field.get(owner);
        } catch (final IllegalAccessException failure) {
            throw new IllegalStateException("Cannot read Cloud's Paper handler", failure);
        }

    }

    private static void write(
            final @NotNull Field field,
            final @NotNull Object owner,
            final @Nullable Object value
    ) {

        try {
            field.set(owner, value);
        } catch (final IllegalAccessException failure) {
            throw new IllegalStateException("Cannot update Cloud's Paper handler", failure);
        }

    }

}
