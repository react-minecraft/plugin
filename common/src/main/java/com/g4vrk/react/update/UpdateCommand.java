package com.g4vrk.react.update;

import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import com.g4vrk.react.extension.ExtensionManager.RebootResult;
import com.g4vrk.react.extension.descriptor.ExtensionKind;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/**
 * What {@code /react update} does apart from the chat: checks, then reboots the downloaded RCPs
 * and addons the way {@code /react reboot <name>} does when {@code auto-reboot} is on. The plugin
 * jar is never applied here, it waits in the update folder for a server restart.
 */
public final class UpdateCommand {

    private final Function<@Nullable String, Optional<CompletableFuture<List<UpdateResult>>>> checker;
    private final BooleanSupplier autoReboot;
    private final BiFunction<ExtensionKind, String, CompletableFuture<RebootResult>> rebooter;
    private final Logger logger;

    /**
     * @param checker    starts a check of a target, or of everything for {@code null}, and is empty
     *                   while another check runs
     * @param autoReboot the {@code auto-reboot} setting, read after the check
     * @param rebooter   reboots one extension
     * @param logger     where a failed reboot is told
     */
    public UpdateCommand(
            final @NotNull Function<@Nullable String, Optional<CompletableFuture<List<UpdateResult>>>> checker,
            final @NotNull BooleanSupplier autoReboot,
            final @NotNull BiFunction<ExtensionKind, String, CompletableFuture<RebootResult>> rebooter,
            final @NotNull Logger logger
    ) {

        this.checker = checker;
        this.autoReboot = autoReboot;
        this.rebooter = rebooter;
        this.logger = logger;

    }

    /**
     * Starts one run.
     *
     * @param target {@code plugin}, the name of an RCP or an addon, or {@code null} for all of them
     * @return the results in check order, or empty when a check is already running. The list is
     *         empty when nothing matched or nothing is enabled.
     */
    public @NotNull Optional<CompletableFuture<List<UpdateResult>>> run(
            final @Nullable String target
    ) {

        return checker.apply(target).map(checked -> checked.thenCompose(this::finish));

    }

    private @NotNull CompletableFuture<List<UpdateResult>> finish(
            final @NotNull List<UpdateResult> results
    ) {

        if (!autoReboot.getAsBoolean()) {
            return CompletableFuture.completedFuture(results);
        }
        CompletableFuture<List<UpdateResult>> chain = CompletableFuture.completedFuture(new ArrayList<>(results.size()));
        for (final UpdateResult result : results) {
            chain = chain.thenCompose(done -> reboot(result).thenApply(next -> {
                done.add(next);
                return done;
            }));
        }
        return chain;

    }

    private @NotNull CompletableFuture<UpdateResult> reboot(
            final @NotNull UpdateResult result
    ) {

        if (result.outcome() != UpdateOutcome.DOWNLOADED || result.kind() == UpdateDownloadedEvent.Kind.PLUGIN) {
            return CompletableFuture.completedFuture(result);
        }
        final ExtensionKind kind = result.kind() == UpdateDownloadedEvent.Kind.RCP
                ? ExtensionKind.RCP
                : ExtensionKind.ADDON;
        return rebooter.apply(kind, result.name()).handle((rebooted, failure) -> {
            if (failure != null) {
                logger.error("Could not reboot '{}' after its update", result.name(), failure);
                return result.with(UpdateOutcome.REBOOT_FAILED);
            }
            if (rebooted.empty() || !rebooted.failed().isEmpty()) {
                return result.with(UpdateOutcome.REBOOT_FAILED);
            }
            return result.with(UpdateOutcome.REBOOTED);
        });

    }

}
