package com.g4vrk.react.api.rcp.capture;

import org.jetbrains.annotations.ApiStatus;

/**
 * One active subscription to a {@link PacketCapture}.
 */
@ApiStatus.NonExtendable
@ApiStatus.AvailableSince("2.0")
public interface CaptureSubscription extends AutoCloseable {

    /**
     * Stops delivering segments. Closing twice does nothing.
     */
    @Override
    void close();

}
