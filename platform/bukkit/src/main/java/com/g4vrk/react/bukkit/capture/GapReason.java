package com.g4vrk.react.bukkit.capture;

/**
 * Why a segment is missing something.
 */
final class GapReason {

    static final int DECODE = 1;
    static final int INVALID = 2;
    static final int OVERFLOW = 3;
    static final int RATE = 4;
    static final int MARKER_STALLED = 5;
    static final int MARKER_ORDER = 6;
    static final int REGION = 7;

    private GapReason() {

    }

}
