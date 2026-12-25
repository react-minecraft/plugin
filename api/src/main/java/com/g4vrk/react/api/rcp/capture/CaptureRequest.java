package com.g4vrk.react.api.rcp.capture;

import org.jetbrains.annotations.ApiStatus;

/**
 * What a subscriber wants recorded beyond the basic events.
 *
 * <p>With several subscribers everything any of them asks for is recorded.</p>
 *
 * @param mobs   whether living entities other than players and mannequins are tracked as targets
 * @param blocks whether block snapshots and block changes around crystal fights are recorded
 */
@ApiStatus.AvailableSince("2.0")
public record CaptureRequest(
        boolean mobs,
        boolean blocks
) {
}
