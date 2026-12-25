package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;

import java.util.function.IntConsumer;

/**
 * Sends the markers of a recorded connection and writes their sending and replies.
 */
final class MarkerStream {

    private final ConnectionCapture capture;
    private final MarkerClock clock;
    private final IntConsumer sender;

    private boolean stalled;
    private boolean scheduled;
    private int scheduledReason;

    MarkerStream(
            final @NotNull ConnectionCapture capture,
            final @NotNull MarkerClock clock,
            final @NotNull IntConsumer sender
    ) {

        this.capture = capture;
        this.clock = clock;
        this.sender = sender;

    }

    @NotNull MarkerClock clock() {

        return clock;

    }

    /**
     * Asks for a marker after the packet being sent.
     *
     * @return whether {@link #sendScheduled()} has to be called once that packet is out
     */
    boolean schedule(
            final int reason
    ) {

        if (!capture.recording() || !capture.active() || scheduled) {
            return false;
        }
        scheduled = true;
        scheduledReason = reason;
        return true;

    }

    void sendScheduled() {

        if (scheduled) {
            scheduled = false;
            if (capture.recording()) {
                send(scheduledReason);
            }
        }

    }

    void send(
            final int reason
    ) {

        final int number = clock.next();
        if (number == 0) {
            if (!stalled) {
                stalled = true;
                capture.gap(GapReason.MARKER_STALLED, 0);
            }
            return;
        }
        sender.accept(clock.id(number));
        final SegmentWriter out = capture.open(EventKind.MARKER_SENT, false);
        if (out != null) {
            out.varInt(number).u8(reason).end();
        }

    }

    /**
     * @param result the result of {@link MarkerClock#reply(int)}
     */
    void reply(
            final int result
    ) {

        if (result <= 0) {
            capture.gap(GapReason.MARKER_ORDER, 0);
        }
        if (result == 0) {
            return;
        }
        stalled = false;
        final SegmentWriter out = capture.open(EventKind.MARKER_ACKED, false);
        if (out != null) {
            out.varInt(Math.abs(result)).end();
        }

    }

}
