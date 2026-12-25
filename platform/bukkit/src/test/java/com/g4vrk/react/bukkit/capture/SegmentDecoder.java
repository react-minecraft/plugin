package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureSegment;
import org.jetbrains.annotations.NotNull;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads format 1 the way a consumer does: only from the bytes of one segment.
 */
final class SegmentDecoder {

    record Event(
            int kind,
            boolean cancelled,
            @NotNull List<Object> fields
    ) {
    }

    private final ByteBuffer data;
    private final List<String> states = new ArrayList<>();
    private List<Object> fields;

    private SegmentDecoder(
            final @NotNull ByteBuffer data
    ) {

        this.data = data;

    }

    static @NotNull List<Event> decode(
            final @NotNull CaptureSegment segment
    ) {

        final SegmentDecoder decoder = new SegmentDecoder(segment.data());
        final List<Event> events = new ArrayList<>();
        while (decoder.data.hasRemaining()) {
            events.add(decoder.event());
        }
        return events;

    }

    private @NotNull Event event() {

        final int raw = u8();
        final int kind = raw & 0x7F;
        varInt();
        fields = new ArrayList<>();
        switch (kind) {
            case EventKind.ANCHOR -> anchor();
            case EventKind.MOVEMENT -> movement();
            case EventKind.TICK_END, EventKind.BUNDLE -> {
            }
            case EventKind.INPUT, EventKind.SWING, EventKind.SLOT, EventKind.PLAYER_ACTION -> bytes(1);
            case EventKind.ATTACK -> {
                integer();
                bytes(1);
            }
            case EventKind.INTERACT -> {
                integer();
                bytes(1);
                optionalFloats(3);
            }
            case EventKind.USE_ITEM -> {
                bytes(1);
                integer();
                optionalFloats(2);
            }
            case EventKind.PLACEMENT -> {
                ints(3);
                bytes(1);
                floats(3);
                bytes(2);
                integer();
            }
            case EventKind.DIGGING -> {
                bytes(1);
                ints(3);
                bytes(1);
                integer();
            }
            case EventKind.WINDOW_CLICK -> {
                bytes(1);
                fields.add((int) data.getShort());
                bytes(2);
            }
            case EventKind.WINDOW_CLOSE -> bytes(2);
            case EventKind.MARKER_SENT -> {
                integer();
                bytes(1);
            }
            case EventKind.MARKER_ACKED, EventKind.BLOCK_ACK -> integer();
            case EventKind.TARGET_APPEARED -> {
                bytes(1);
                integer();
                string();
                doubles(3);
            }
            case EventKind.TARGET_MOVED -> {
                bytes(1);
                fields.add((int) data.getShort());
                fields.add((int) data.getShort());
                fields.add((int) data.getShort());
            }
            case EventKind.TARGET_TELEPORTED -> {
                bytes(1);
                doubles(3);
                integer();
            }
            case EventKind.TARGET_REMOVED -> {
                bytes(1);
                integer();
                bytes(1);
            }
            case EventKind.TARGET_STATE -> state();
            case EventKind.KNOCKBACK -> doubles(3);
            case EventKind.TELEPORT -> teleport();
            case EventKind.ENTITY_STATUS -> bytes(2);
            case EventKind.BLOCK_CHANGE -> {
                ints(3);
                blockState();
            }
            case EventKind.BLOCK_SNAPSHOT -> snapshot();
            case EventKind.WORLD -> {
                string();
                ints(2);
                bytes(1);
            }
            case EventKind.HELD_ITEM -> {
                bytes(1);
                string();
                floats(1);
            }
            case EventKind.GAP -> {
                bytes(1);
                integer();
            }
            default -> throw new AssertionError("Unknown kind " + kind);
        }
        return new Event(kind, (raw & EventKind.CANCELLED) != 0, fields);

    }

    private void anchor() {

        fields.add(data.getLong());
        integer();
        integer();
        bytes(1);
        doubles(3);
        floats(2);
        bytes(1);
        final int targets = u8();
        fields.add(targets);
        for (int i = 0; i < targets; i++) {
            bytes(1);
            integer();
            string();
            doubles(3);
            bytes(1);
            floats(1);
            integer();
        }

    }

    private void movement() {

        final int flags = u8();
        fields.add(flags);
        if ((flags & 1) != 0) {
            doubles(3);
        }
        if ((flags & 2) != 0) {
            floats(2);
        }

    }

    private void state() {

        bytes(1);
        final int mask = u8();
        fields.add(mask);
        if ((mask & 1) != 0) {
            bytes(1);
        }
        if ((mask & 2) != 0) {
            floats(1);
        }
        if ((mask & 4) != 0) {
            integer();
        }

    }

    private void teleport() {

        final int side = u8();
        fields.add(side);
        integer();
        if (side == 0) {
            doubles(3);
            floats(2);
            integer();
        }

    }

    private void snapshot() {

        string();
        ints(3);
        final int cells = u8() * u8() * u8();
        final int palette = varInt();
        fields.add(palette);
        for (int i = 0; i < palette; i++) {
            string();
        }
        int read = 0;
        while (read < cells) {
            read += varInt();
            u8();
        }
        if (read != cells) {
            throw new AssertionError("Runs exceed the volume");
        }

    }

    private void blockState() {

        final int number = varInt();
        if (number == states.size()) {
            final byte[] text = new byte[varInt()];
            data.get(text);
            states.add(new String(text, StandardCharsets.UTF_8));
        }
        fields.add(states.get(number));

    }

    private void optionalFloats(
            final int count
    ) {

        final int present = u8();
        fields.add(present);
        if (present == 1) {
            floats(count);
        }

    }

    private int u8() {

        return data.get() & 0xFF;

    }

    private int varInt() {

        int value = 0;
        int shift = 0;
        int part;
        do {
            part = u8();
            value |= (part & 0x7F) << shift;
            shift += 7;
        } while ((part & 0x80) != 0);
        return value;

    }

    private void bytes(
            final int count
    ) {

        for (int i = 0; i < count; i++) {
            fields.add(u8());
        }

    }

    private void integer() {

        fields.add(varInt());

    }

    private void ints(
            final int count
    ) {

        for (int i = 0; i < count; i++) {
            fields.add(data.getInt());
        }

    }

    private void floats(
            final int count
    ) {

        for (int i = 0; i < count; i++) {
            fields.add(data.getFloat());
        }

    }

    private void doubles(
            final int count
    ) {

        for (int i = 0; i < count; i++) {
            fields.add(data.getDouble());
        }

    }

    private void string() {

        final byte[] text = new byte[varInt()];
        data.get(text);
        fields.add(new String(text, StandardCharsets.UTF_8));

    }

}
