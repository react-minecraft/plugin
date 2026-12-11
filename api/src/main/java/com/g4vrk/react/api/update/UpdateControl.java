package com.g4vrk.react.api.update;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

/**
 * Starts the update of the plugin and the RCPs on demand.
 *
 * <p>This runs the same signed-release check as the periodic one and honours {@code update/*.yml}: disabled or
 * pinned components are left alone. Downloaded jars are only staged and replace the running ones after a restart,
 * nothing is loaded while the server runs. Every method may be called from any thread.</p>
 *
 * @since 2.0.2
 */
@ApiStatus.NonExtendable
@ApiStatus.AvailableSince("2.0")
public interface UpdateControl {

    /**
     * Starts a check and download in the background.
     *
     * @return {@code true} when it started, {@code false} when one is already running or updates are not running
     */
    boolean request();

    /**
     * Reads where the update stands. Never blocks on the network.
     *
     * @return the current status
     */
    @NotNull UpdatePhase phase();

}
