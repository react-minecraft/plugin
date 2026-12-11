package com.g4vrk.react.update;

import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import com.g4vrk.react.extension.ExtensionManager.RebootResult;
import com.g4vrk.react.extension.descriptor.ExtensionKind;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies what {@code /react update} does with the results of a check.
 */
final class UpdateCommandTest {

    private static final UpdateResult PLUGIN = result(UpdateDownloadedEvent.Kind.PLUGIN, "plugin", UpdateOutcome.DOWNLOADED);
    private static final UpdateResult RCP = result(UpdateDownloadedEvent.Kind.RCP, "React", UpdateOutcome.DOWNLOADED);
    private static final UpdateResult ADDON = result(UpdateDownloadedEvent.Kind.ADDON, "Shop", UpdateOutcome.DOWNLOADED);
    private static final UpdateResult CURRENT = result(UpdateDownloadedEvent.Kind.ADDON, "Maps", UpdateOutcome.UP_TO_DATE);

    private final List<String> targets = new ArrayList<>();
    private final List<String> rebooted = new ArrayList<>();

    @Test
    void answersBusyWhileACheckRuns() {

        final UpdateCommand command = new UpdateCommand(
                target -> Optional.empty(),
                () -> true,
                (kind, name) -> CompletableFuture.completedFuture(done(name)),
                NOPLogger.NOP_LOGGER
        );

        assertTrue(command.run(null).isEmpty());
        assertTrue(rebooted.isEmpty());

    }

    @Test
    void passesTheTargetToTheCheck() {

        final UpdateCommand command = command(List.of(), false, (kind, name) -> CompletableFuture.completedFuture(done(name)));

        command.run("Shop");
        command.run(null);

        assertEquals(Arrays.asList("Shop", null), targets);

    }

    @Test
    void rebootsDownloadedExtensionsWhenAutoRebootIsOn() {

        final UpdateCommand command = command(
                List.of(PLUGIN, RCP, ADDON, CURRENT),
                true,
                (kind, name) -> {
                    rebooted.add(kind + ":" + name);
                    return CompletableFuture.completedFuture(done(name));
                }
        );

        final List<UpdateResult> results = command.run(null).orElseThrow().join();

        assertEquals(List.of("RCP:React", "ADDON:Shop"), rebooted);
        assertEquals(
                List.of(UpdateOutcome.DOWNLOADED, UpdateOutcome.REBOOTED, UpdateOutcome.REBOOTED, UpdateOutcome.UP_TO_DATE),
                results.stream().map(UpdateResult::outcome).toList()
        );
        assertEquals(List.of("plugin", "React", "Shop", "Maps"), results.stream().map(UpdateResult::name).toList());

    }

    @Test
    void leavesDownloadsToTheUserWhenAutoRebootIsOff() {

        final UpdateCommand command = command(
                List.of(PLUGIN, RCP, ADDON, CURRENT),
                false,
                (kind, name) -> {
                    rebooted.add(name);
                    return CompletableFuture.completedFuture(done(name));
                }
        );

        final List<UpdateResult> results = command.run(null).orElseThrow().join();

        assertTrue(rebooted.isEmpty());
        assertEquals(List.of(PLUGIN, RCP, ADDON, CURRENT), results);

    }

    @Test
    void reportsAFailedReboot() {

        final BiFunction<ExtensionKind, String, CompletableFuture<RebootResult>> rebooter = (kind, name) -> switch (name) {
            case "React" -> CompletableFuture.completedFuture(new RebootResult(List.of(), List.of(), List.of(name)));
            case "Shop" -> CompletableFuture.completedFuture(new RebootResult(List.of(), List.of(), List.of()));
            default -> CompletableFuture.failedFuture(new IllegalStateException("closed"));
        };
        final UpdateCommand command = command(List.of(RCP, ADDON, result(UpdateDownloadedEvent.Kind.ADDON, "Maps", UpdateOutcome.DOWNLOADED)), true, rebooter);

        final List<UpdateResult> results = command.run(null).orElseThrow().join();

        assertEquals(
                List.of(UpdateOutcome.REBOOT_FAILED, UpdateOutcome.REBOOT_FAILED, UpdateOutcome.REBOOT_FAILED),
                results.stream().map(UpdateResult::outcome).toList()
        );

    }

    private UpdateCommand command(
            final List<UpdateResult> results,
            final boolean autoReboot,
            final BiFunction<ExtensionKind, String, CompletableFuture<RebootResult>> rebooter
    ) {

        return new UpdateCommand(
                target -> {
                    targets.add(target);
                    return Optional.of(CompletableFuture.completedFuture(results));
                },
                () -> autoReboot,
                rebooter,
                NOPLogger.NOP_LOGGER
        );

    }

    private static RebootResult done(
            final String name
    ) {

        return new RebootResult(List.of(), List.of(name), List.of());

    }

    private static UpdateResult result(
            final UpdateDownloadedEvent.Kind kind,
            final String name,
            final UpdateOutcome outcome
    ) {

        return new UpdateResult(kind, name, outcome, "2.0.3", null);

    }

}
