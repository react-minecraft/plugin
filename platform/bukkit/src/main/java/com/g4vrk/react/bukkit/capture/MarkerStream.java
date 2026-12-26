package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureSignal;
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

    boolean eventEnabled() {

        return capture.active() && (capture.baseSignals() & CaptureSignal.EVENT_MARKER) != 0L;

    }

    void send(
            final int reason
    ) {

        if (!capture.recording() || (capture.baseSignals() & CaptureSignal.MARKER) == 0L) {
            return;
        }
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
