package com.g4vrk.react.bukkit.capture;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/**
 * Takes the replies to our markers out of the pipeline before the packet decoder, so neither
 * the server nor other plugins see them. Every other frame passes unchanged.
 */
final class MarkerFilter extends ChannelInboundHandlerAdapter {

    static final String NAME = "react-capture-markers";
    private static final long NO_MATCH = Long.MIN_VALUE;

    private final MarkerClock clock;
    private final BooleanSupplier playing;
    private final int packetId;

    private @Nullable IntConsumer replies;

    /**
     * @param packetId the id of the pong or window confirmation packet of the client
     * @param clock    the markers of the connection
     * @param playing  whether the connection decodes play packets
     */
    MarkerFilter(
            final int packetId,
            final @NotNull MarkerClock clock,
            final @NotNull BooleanSupplier playing
    ) {

        this.packetId = packetId;
        this.clock = clock;
        this.playing = playing;

    }

    @NotNull MarkerClock clock() {

        return clock;

    }

    /**
     * @param replies receives the result of {@link MarkerClock#reply(int)} for every consumed
     *                reply, or {@code null} to only consume them
     */
    void replies(
            final @Nullable IntConsumer replies
    ) {

        this.replies = replies;

    }

    /**
     * Stops reporting to a receiver unless another one took its place.
     */
    void detach(
            final @NotNull IntConsumer receiver
    ) {

        if (replies == receiver) {
            replies = null;
        }

    }

    boolean idle() {

        return replies == null;

    }

    @Override
    public void channelRead(
            final @NotNull ChannelHandlerContext context,
            final @NotNull Object message
    ) throws Exception {

        if (message instanceof ByteBuf buffer && consume(buffer)) {
            buffer.release();
            return;
        }
        super.channelRead(context, message);

    }

    private boolean consume(
            final @NotNull ByteBuf buffer
    ) {

        final long match = match(buffer);
        if (match == NO_MATCH || !playing.getAsBoolean()) {
            return false;
        }
        final int id = (int) match;
        final int result = clock.reply(id);
        if (result == 0 && !(clock.wide() && clock.ownRange(id))) {
            return false;
        }
        if (replies != null) {
            replies.accept(result);
        }
        return true;

    }

    private long match(
            final @NotNull ByteBuf buffer
    ) {

        int index = buffer.readerIndex();
        final int readable = buffer.readableBytes();
        if (readable < 5 || readable > 6) {
            return NO_MATCH;
        }
        int packet = buffer.getByte(index++);
        if (packet < 0) {
            packet = (packet & 0x7F) | (buffer.getByte(index++) << 7);
        }
        if (packet != packetId || buffer.writerIndex() - index != 4) {
            return NO_MATCH;
        }
        if (clock.wide()) {
            return buffer.getInt(index);
        }
        if (buffer.getByte(index) != 0 || buffer.getByte(index + 3) != 1) {
            return NO_MATCH;
        }
        return buffer.getShort(index + 1);

    }

}
