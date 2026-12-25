package com.g4vrk.react.bukkit.capture;

import org.jetbrains.annotations.NotNull;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The reused buffer of one connection. Holds the events of the current segment within its
 * size and event count limits.
 */
final class SegmentWriter {

    static final int LIMIT = 48 * 1024;
    static final int MAX_EVENTS = 2000;
    private static final int INITIAL = 2048;

    private final Map<String, Integer> states = new HashMap<>();

    private ByteBuffer buffer = allocate(INITIAL);
    private long lastTime;
    private long previousTime;
    private int mark;
    private int events;
    private int dropReason;
    private int lost;

    void reset() {

        buffer.clear();
        states.clear();
        lastTime = -1L;
        events = 0;
        dropReason = 0;
        lost = 0;

    }

    /**
     * Starts an event.
     *
     * @param kind the kind byte
     * @param time the time since the start of the session in 0.1 ms
     * @return whether the event is accepted; when true {@link #end()} must follow its fields
     */
    boolean begin(
            final int kind,
            final long time
    ) {

        if (dropReason == 0 && events >= MAX_EVENTS) {
            dropReason = GapReason.RATE;
        }
        if (dropReason != 0) {
            lost++;
            return false;
        }
        mark = buffer.position();
        previousTime = lastTime;
        header(kind, time);
        return true;

    }

    /**
     * Finishes the started event, removing it when it does not fit.
     *
     * @return whether the event was kept
     */
    boolean end() {

        if (buffer.position() > LIMIT) {
            buffer.position(mark);
            lastTime = previousTime;
            dropReason = GapReason.OVERFLOW;
            lost = 1;
            return false;
        }
        events++;
        return true;

    }

    /**
     * Appends the gap of the events dropped by the limits.
     *
     * @param time the time since the start of the session in 0.1 ms
     * @return whether anything was dropped
     */
    boolean finish(
            final long time
    ) {

        if (dropReason == 0) {
            return false;
        }
        header(EventKind.GAP, time);
        u8(dropReason).varInt(lost);
        return true;

    }

    /**
     * The written events, backed by the buffer that the next segment reuses.
     *
     * @return the events
     */
    @NotNull ByteBuffer bytes() {

        return ByteBuffer.wrap(buffer.array(), 0, buffer.position());

    }

    private void header(
            final int kind,
            final long time
    ) {

        u8(kind);
        varInt(lastTime < 0L ? 0 : (int) Math.min(Integer.MAX_VALUE, time - lastTime));
        lastTime = time;

    }

    @NotNull SegmentWriter u8(
            final int value
    ) {

        ensure(1).put((byte) value);
        return this;

    }

    @NotNull SegmentWriter i16(
            final int value
    ) {

        ensure(2).putShort((short) value);
        return this;

    }

    @NotNull SegmentWriter i32(
            final int value
    ) {

        ensure(4).putInt(value);
        return this;

    }

    @NotNull SegmentWriter i64(
            final long value
    ) {

        ensure(8).putLong(value);
        return this;

    }

    @NotNull SegmentWriter f32(
            final float value
    ) {

        ensure(4).putFloat(value);
        return this;

    }

    @NotNull SegmentWriter f64(
            final double value
    ) {

        ensure(8).putDouble(value);
        return this;

    }

    @NotNull SegmentWriter varInt(
            final int value
    ) {

        int rest = value;
        while ((rest & ~0x7F) != 0) {
            u8((rest & 0x7F) | 0x80);
            rest >>>= 7;
        }
        return u8(rest);

    }

    @NotNull SegmentWriter string(
            final @NotNull String value
    ) {

        final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        varInt(bytes.length);
        ensure(bytes.length).put(bytes);
        return this;

    }

    /**
     * Writes a block state: its number in this segment, followed by the string when new.
     *
     * @param state the block state
     * @return this writer
     */
    @NotNull SegmentWriter state(
            final @NotNull String state
    ) {

        final Integer known = states.get(state);
        if (known != null) {
            return varInt(known);
        }
        final int number = states.size();
        states.put(state, number);
        return varInt(number).string(state);

    }

    private @NotNull ByteBuffer ensure(
            final int bytes
    ) {

        if (buffer.remaining() < bytes) {
            final ByteBuffer grown = allocate(Math.max(buffer.capacity() * 2, buffer.position() + bytes));
            buffer.flip();
            buffer = grown.put(buffer);
        }
        return buffer;

    }

    private static @NotNull ByteBuffer allocate(
            final int capacity
    ) {

        return ByteBuffer.allocate(capacity).order(ByteOrder.LITTLE_ENDIAN);

    }

}
