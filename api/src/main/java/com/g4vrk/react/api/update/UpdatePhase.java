package com.g4vrk.react.api.update;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Where the update of the plugin and the RCPs stands.
 *
 * @param state one of the {@code STATE_} constants
 * @param note  a short plain-text detail such as the staged versions or the reason of a failure, empty when
 *              there is nothing to add; it holds no stack traces, paths or secrets
 * @since 2.0.2
 */
@ApiStatus.AvailableSince("2.0")
public record UpdatePhase(
        @NotNull String state,
        @NotNull String note
) {

    /**
     * Nothing is downloaded or waiting.
     */
    public static final String STATE_IDLE = "idle";

    /**
     * A check or a download is running.
     */
    public static final String STATE_DOWNLOADING = "downloading";

    /**
     * A verified jar is downloaded and replaces the old one after a restart.
     */
    public static final String STATE_STAGED = "staged";

    /**
     * The last check or download did not succeed.
     */
    public static final String STATE_FAILED = "failed";

    /**
     * Updates are switched off in {@code update/*.yml}.
     */
    public static final String STATE_DISABLED = "disabled";

    public UpdatePhase {

        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(note, "note");

    }

}
