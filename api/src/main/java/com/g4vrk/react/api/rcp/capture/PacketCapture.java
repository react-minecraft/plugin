package com.g4vrk.react.api.rcp.capture;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

/**
 * Records the packets of checked players as a stream of one-second segments.
 *
 * <p>Nothing is recorded while there is no subscriber.</p>
 */
@ApiStatus.NonExtendable
@ApiStatus.AvailableSince("2.0")
public interface PacketCapture {

    /**
     * Starts delivering segments to a listener until the returned subscription is closed.
     *
     * @param request  what to record beyond the basic events
     * @param listener the receiver of the segments
     * @return the subscription; closing it twice does nothing
     * @throws IllegalStateException when the subscriber is already disabled
     */
    @NotNull CaptureSubscription subscribe(
            final @NotNull CaptureRequest request,
            final @NotNull CaptureListener listener
    );

}
