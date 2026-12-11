package com.g4vrk.react.update;

import com.g4vrk.react.update.UpdateService.UpdateState;
import com.g4vrk.react.update.component.UpdateTargetScanner.TargetComponent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Picks the components {@code /react update} checks and turns what the check left in the
 * statuses into results.
 */
final class UpdateSelection {

    static final String PLUGIN = "plugin";

    private UpdateSelection() {

        throw new UnsupportedOperationException("Utility class");

    }

    /**
     * Checks the selected components in order.
     *
     * @param components the components on disk
     * @param target     {@code plugin}, the name of an RCP or an addon, or {@code null} for all
     * @param check      checks one component and tells whether a new jar was downloaded
     * @param statuses   what the checks leave, by lower case repository
     * @return a result for each selected component. A disabled one has a result only when it was named.
     */
    static @NotNull List<UpdateResult> run(
            final @NotNull List<TargetComponent> components,
            final @Nullable String target,
            final @NotNull Predicate<TargetComponent> check,
            final @NotNull Map<String, UpdateState> statuses
    ) {

        final List<UpdateResult> results = new ArrayList<>();
        for (final TargetComponent component : components) {
            if (!selected(component, target)) {
                continue;
            }
            final boolean fresh = check.test(component);
            final UpdateResult result = result(
                    component,
                    fresh,
                    target != null,
                    statuses.get(component.repository().toLowerCase(Locale.ROOT))
            );
            if (result != null) {
                results.add(result);
            }
        }
        return results;

    }

    static boolean selected(
            final @NotNull TargetComponent component,
            final @Nullable String target
    ) {

        if (target == null) {
            return true;
        }
        if (target.equalsIgnoreCase(PLUGIN)) {
            return component.extension() == null;
        }
        return component.extension() != null && component.name().equalsIgnoreCase(target);

    }

    private static @Nullable UpdateResult result(
            final @NotNull TargetComponent component,
            final boolean fresh,
            final boolean named,
            final @Nullable UpdateState state
    ) {

        final String name = component.extension() == null ? PLUGIN : component.name();
        final String word = state == null ? "failed" : state.state();
        final String version = state == null ? null : state.version();
        if (Thread.currentThread().isInterrupted()) {
            return new UpdateResult(component.kind(), name, UpdateOutcome.FAILED, null, "failed");
        }
        if (fresh || word.equals("staged")) {
            return new UpdateResult(component.kind(), name, UpdateOutcome.DOWNLOADED, version, null);
        }
        if (word.equals("up to date")) {
            return new UpdateResult(component.kind(), name, UpdateOutcome.UP_TO_DATE, version, null);
        }
        if (word.equals("disabled") && !named) {
            return null;
        }
        return new UpdateResult(component.kind(), name, UpdateOutcome.FAILED, version, word);

    }

}
