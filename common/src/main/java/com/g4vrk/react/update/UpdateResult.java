package com.g4vrk.react.update;

import com.g4vrk.react.api.event.plugin.UpdateDownloadedEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * What one component looks like after {@code /react update}.
 *
 * @param kind    whether it is the plugin, an RCP or an addon
 * @param name    {@code plugin}, or the name of the RCP or addon
 * @param outcome how the check ended
 * @param version the version of the release, or {@code null} when it is unknown
 * @param detail  a short state word for a failure, or {@code null}
 */
public record UpdateResult(
        @NotNull UpdateDownloadedEvent.Kind kind,
        @NotNull String name,
        @NotNull UpdateOutcome outcome,
        @Nullable String version,
        @Nullable String detail
) {

    /**
     * The same component with another outcome.
     *
     * @param outcome the new outcome
     * @return the result
     */
    public @NotNull UpdateResult with(
            final @NotNull UpdateOutcome outcome
    ) {

        return new UpdateResult(kind, name, outcome, version, detail);

    }

}
