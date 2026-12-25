package com.g4vrk.react.api.rcp.capture;

import com.g4vrk.react.api.rcp.player.RCPPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.UUID;

/**
 * Receives the segments of one {@link PacketCapture} subscription.
 *
 * <p>Both methods run on the network thread of the player and must return immediately.</p>
 */
@ApiStatus.OverrideOnly
@ApiStatus.AvailableSince("2.0")
public interface CaptureListener {

    /**
     * Called for every finished segment.
     *
     * @param player  the recorded player
     * @param segment the segment
     */
    void onSegment(
            final @NotNull RCPPlayer player,
            final @NotNull CaptureSegment segment
    );

    /**
     * Called when a recorded connection closes, after its last segment.
     *
     * @param player     the unique id of the player
     * @param connection the number of the closed connection
     */
    void onEnd(
            final @NotNull UUID player,
            final long connection
    );

}
