package com.g4vrk.react.bukkit.capture;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class MarkerFilterTest {

    private static final int PACKET = 0x1D;

    private final List<Integer> results = new ArrayList<>();

    @Test
    void consumesOwnRepliesAndPassesForeignOnes() {

        final MarkerClock clock = new MarkerClock(true);
        final EmbeddedChannel channel = channel(clock);
        final int first = clock.id(clock.next());
        final int second = clock.id(clock.next());

        channel.writeInbound(pong(second));
        channel.writeInbound(pong(first));
        channel.writeInbound(pong(MarkerClock.WIDE_PREFIX | 9));
        assertNull(channel.readInbound());
        assertEquals(List.of(-2, 1, 0), results);

        final ByteBuf foreign = pong(0x52430001);
        channel.writeInbound(foreign);
        final Object passed = channel.readInbound();
        assertSame(foreign, passed);
        foreign.release();
        channel.finishAndReleaseAll();

    }

    @Test
    void leavesUnknownNarrowIdsToTheirOwner() {

        final MarkerClock clock = new MarkerClock(false);
        final EmbeddedChannel channel = channel(clock);
        final int id = clock.id(clock.next());

        final ByteBuf unknown = confirmation(id + 1);
        channel.writeInbound(unknown);
        final Object passed = channel.readInbound();
        assertSame(unknown, passed);
        unknown.release();

        channel.writeInbound(confirmation(id));
        assertNull(channel.readInbound());
        assertEquals(List.of(1), results);
        channel.finishAndReleaseAll();

    }

    private @NotNull EmbeddedChannel channel(
            final @NotNull MarkerClock clock
    ) {

        final MarkerFilter filter = new MarkerFilter(PACKET, clock, () -> true);
        filter.replies(results::add);
        return new EmbeddedChannel(filter);

    }

    private static @NotNull ByteBuf pong(
            final int id
    ) {

        return Unpooled.buffer().writeByte(PACKET).writeInt(id);

    }

    private static @NotNull ByteBuf confirmation(
            final int id
    ) {

        return Unpooled.buffer().writeByte(PACKET).writeByte(0).writeShort(id).writeByte(1);

    }

}
