package com.g4vrk.react.api.rcp.capture;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Duration;
import java.util.Objects;

/**
 * About one second of one connection, readable without the previous segments.
 *
 * <p>The events are little-endian with Minecraft varints and are opaque to consumers that
 * only forward them.</p>
 *
 * @param connection     the number of the connection, new at every join
 * @param index          the number of the segment within its connection, from 0 without gaps
 * @param format         the number of the event format
 * @param start          the time from the start of recording this connection
 * @param duration       how long the segment covers
 * @param ticks          the number of server side 50 ms periods covered
 * @param flags          which fight events the segment holds, see the constants of this class
 * @param signals        what can be recorded, see {@link CaptureSignal}
 * @param serverProtocol the protocol version of the server
 * @param clientProtocol the protocol version of the client, or 0 when unknown
 * @param data           the events; a read-only copy
 */
@ApiStatus.AvailableSince("2.0")
public record CaptureSegment(
        long connection,
        int index,
        int format,
        @NotNull Duration start,
        @NotNull Duration duration,
        int ticks,
        int flags,
        long signals,
        int serverProtocol,
        int clientProtocol,
        @NotNull ByteBuffer data
) {

    /**
     * The player attacked an entity.
     */
    public static final int ATTACK = 1;

    /**
     * An end crystal appeared, was attacked or disappeared nearby.
     */
    public static final int CRYSTAL = 1 << 1;

    /**
     * A respawn anchor appeared or changed nearby.
     */
    public static final int ANCHOR = 1 << 2;

    /**
     * A totem saved the player or a tracked target.
     */
    public static final int TOTEM = 1 << 3;

    /**
     * Something is missing from the segment.
     */
    public static final int GAP = 1 << 4;

    /**
     * Copies the remaining bytes of the given buffer.
     */
    public CaptureSegment {

        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(duration, "duration");
        data = ByteBuffer.allocate(Objects.requireNonNull(data, "data").remaining())
                .put(data.duplicate())
                .flip()
                .asReadOnlyBuffer();

    }

    /**
     * The events of the segment.
     *
     * @return a new little-endian read-only view positioned at the first event
     */
    @Override
    public @NotNull ByteBuffer data() {

        return data.duplicate().order(ByteOrder.LITTLE_ENDIAN);

    }

}
