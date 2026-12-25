package com.g4vrk.react.api.rcp.capture;

import org.jetbrains.annotations.ApiStatus;

/**
 * Bits of {@link CaptureSegment#signals()}: what can be recorded for a connection.
 *
 * <p>A missing bit means the event was not collected, not that it did not happen.</p>
 */
@ApiStatus.AvailableSince("2.0")
public final class CaptureSignal {

    /**
     * The client reports the end of each of its ticks.
     */
    public static final long TICK_END = 1L;

    /**
     * The client reports its full movement input.
     */
    public static final long INPUT = 1L << 1;

    /**
     * Markers measure when the client received the packets.
     */
    public static final long MARKER = 1L << 2;

    /**
     * A marker follows each crystal spawn and totem use.
     */
    public static final long EVENT_MARKER = 1L << 3;

    /**
     * Item and block actions carry a sequence number.
     */
    public static final long SEQUENCE = 1L << 4;

    /**
     * Bundle boundaries are recorded.
     */
    public static final long BUNDLE = 1L << 5;

    /**
     * Block actions are acknowledged by sequence number.
     */
    public static final long BLOCK_ACK = 1L << 6;

    /**
     * Item use carries the rotation.
     */
    public static final long USE_ROTATION = 1L << 7;

    /**
     * Arm swings carry the hand.
     */
    public static final long SWING_HAND = 1L << 8;

    /**
     * Block snapshots are recorded.
     */
    public static final long BLOCK_SNAPSHOT = 1L << 9;

    /**
     * Mobs are tracked as targets.
     */
    public static final long MOB = 1L << 10;

    /**
     * Placements carry the cursor position and the inside-block state.
     */
    public static final long CURSOR = 1L << 11;

    private CaptureSignal() {

    }

}
