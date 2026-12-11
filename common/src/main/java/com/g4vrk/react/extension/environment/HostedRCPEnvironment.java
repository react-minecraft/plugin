package com.g4vrk.react.extension.environment;

import com.g4vrk.react.extension.descriptor.ExtensionDescriptor;
import com.g4vrk.react.extension.scope.ScopedEnvironment;

import com.g4vrk.react.api.rcp.environment.RCPEnvironment;
import com.g4vrk.react.api.rcp.event.RCPPlayerListener;
import com.g4vrk.react.api.rcp.meta.RCPMetadata;
import com.g4vrk.react.api.rcp.player.RCPPlayer;
import com.g4vrk.react.api.rcp.player.registry.RCPPlayerRegistry;
import com.g4vrk.react.api.rcp.verdict.InferenceResult;
import com.g4vrk.react.api.update.UpdateControl;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.react.rcp.RCPHost;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * The environment of one RCP: verdicts go to the {@link AimAI} check of the player, player
 * listeners get the events of {@link RCPHost}.
 */
public final class HostedRCPEnvironment extends ScopedEnvironment implements RCPEnvironment {

    private final RCPHost host;
    private final RCPMetadata metadata;
    private final UpdateControl updates;
    private final ExecutorService inferenceExecutor;
    private volatile List<RCPPlayerListener> playerListeners = List.of();

    private volatile @Nullable String status;
    private volatile @Nullable Component commandNotice;
    private volatile boolean closed;

    public HostedRCPEnvironment(
            final @NotNull ExtensionContext context,
            final @NotNull ExtensionDescriptor descriptor,
            final @NotNull Path directory,
            final @NotNull ClassLoader classLoader
    ) {

        super(context, descriptor, directory, classLoader);
        this.host = context.rcpHost();
        this.metadata = descriptor.rcpMetadata();
        this.updates = context.updates();
        this.inferenceExecutor = Executors.newSingleThreadExecutor(runnable -> {
            final Thread thread = new Thread(runnable, "React-Inference-" + descriptor.name());
            thread.setDaemon(true);
            return thread;
        });

    }

    @Override
    public @NotNull RCPMetadata metadata() {

        return metadata;

    }

    @Override
    public @NotNull RCPPlayerRegistry players() {

        return host;

    }

    @Override
    public void fire(final @NotNull RCPPlayer player, final @NotNull InferenceResult result) {

        Objects.requireNonNull(result, "result");
        if (closed || !(player instanceof TrackedPlayerImpl reactPlayer)) {
            return;
        }
        final long generation = reactPlayer.inferenceGeneration();
        if (reactPlayer.inferenceResetting()) {
            return;
        }
        try {
            inferenceExecutor.execute(() -> {
                if (!closed) {
                    reactPlayer.applyInference(generation, result);
                }
            });
        } catch (final RejectedExecutionException ignored) {
            /*
             * Closed while shutting down or rebooting this RCP.
             */
        }

    }

    @Override
    public synchronized void listen(final @NotNull RCPPlayerListener listener) {

        if (closed) {
            throw new IllegalStateException("RCP '" + name() + "' is disabled");
        }
        final List<RCPPlayerListener> updated = new ArrayList<>(playerListeners);
        updated.add(Objects.requireNonNull(listener, "listener"));
        playerListeners = List.copyOf(updated);

    }

    @Override
    public void status(final @Nullable String status) {

        this.status = status;

    }

    /**
     * The status line the RCP set last.
     *
     * @return the status, or {@code null} once the RCP is disabled or when it set none
     */
    public @Nullable String currentStatus() {

        return closed ? null : status;

    }

    @Override
    public synchronized void commandNotice(
            final @Nullable Component notice
    ) {

        this.commandNotice = closed ? null : notice;

    }

    @Override
    public @Nullable UpdateControl updates() {

        return closed ? null : updates;

    }

    /**
     * The command notice component the RCP set last.
     *
     * @return the notice component, or {@code null} once disabled or when none is set
     */
    public @Nullable Component currentCommandNotice() {

        return closed ? null : commandNotice;

    }

    /**
     * The player listeners the RCP added.
     *
     * @return a live view of the listeners
     */
    public @NotNull List<RCPPlayerListener> playerListeners() {

        return playerListeners;

    }

    @Override
    public synchronized void close() {

        closed = true;
        inferenceExecutor.shutdown();
        playerListeners = List.of();
        status = null;
        commandNotice = null;
        super.close();

    }

}
