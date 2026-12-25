package com.g4vrk.react.api.rcp.environment;

import com.g4vrk.react.api.extension.environment.ExtensionEnvironment;
import com.g4vrk.react.api.rcp.capture.PacketCapture;
import com.g4vrk.react.api.rcp.event.RCPPlayerListener;
import com.g4vrk.react.api.rcp.meta.RCPMetadata;
import com.g4vrk.react.api.rcp.player.RCPPlayer;
import com.g4vrk.react.api.rcp.player.registry.RCPPlayerRegistry;
import com.g4vrk.react.api.rcp.verdict.InferenceResult;
import com.g4vrk.react.api.update.UpdateControl;
import net.kyori.adventure.text.Component;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Everything the plugin gives one RCP.
 *
 * <p>Player listeners registered here are removed with the rest of the environment when
 * the RCP is disabled. Registration may happen on any thread.</p>
 */
@ApiStatus.NonExtendable
@ApiStatus.AvailableSince("2.0")
public interface RCPEnvironment extends ExtensionEnvironment {

    /**
     * The RCP's {@code rcp-metadata.yml}.
     *
     * @return the metadata
     */
    @NotNull RCPMetadata metadata();

    /**
     * Online players as an RCP sees them.
     *
     * @return the players
     */
    @NotNull RCPPlayerRegistry players();

    /**
     * Hands a result to the plugin's check, which alerts, punishes, stores history and
     * fires events from it as for any other check. Safe from any thread.
     *
     * @param player the player the result is about
     * @param result the result
     */
    void fire(final @NotNull RCPPlayer player, final @NotNull InferenceResult result);

    /**
     * Receives rotations and player state changes.
     *
     * @param listener the listener
     */
    void listen(final @NotNull RCPPlayerListener listener);

    /**
     * Sets what the RCP reports as its state, shown in {@code /react rcps} and in the
     * {@code %react_model%} placeholder.
     *
     * @param status the state, or {@code null} to clear it
     */
    void status(final @Nullable String status);

    /**
     * Sets an optional notice component displayed below core administrative command outputs while
     * active, or {@code null} to clear it.
     *
     * @param notice the notice component, or {@code null} to clear it
     */
    @ApiStatus.AvailableSince("2.0")
    default void commandNotice(
            final @Nullable Component notice
    ) {

    }

    /**
     * Gives the on-demand update of the plugin and the RCPs.
     *
     * @return the update control, or {@code null} when this host does not run updates
     * @since 2.0.2
     */
    @ApiStatus.AvailableSince("2.0")
    default @Nullable UpdateControl updates() {

        return null;

    }

    /**
     * The packet capture of the platform.
     *
     * @return the capture, or {@code null} when the platform cannot record packets or the RCP is disabled
     */
    @ApiStatus.AvailableSince("2.0")
    default @Nullable PacketCapture capture() {

        return null;

    }

}
