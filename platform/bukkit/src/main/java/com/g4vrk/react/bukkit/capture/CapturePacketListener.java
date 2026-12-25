package com.g4vrk.react.bukkit.capture;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import org.jetbrains.annotations.NotNull;

/**
 * Hands the play packets of both directions to the recorders, after every other listener.
 * The wrapper of the event is restored, so reading never makes PacketEvents encode a packet
 * again or drop the changes of another plugin.
 */
final class CapturePacketListener extends PacketListenerAbstract {

    private final BukkitPacketCapture capture;

    CapturePacketListener(
            final @NotNull BukkitPacketCapture capture
    ) {

        super(PacketListenerPriority.MONITOR);
        this.capture = capture;

    }

    @Override
    public void onPacketReceive(
            final @NotNull PacketReceiveEvent event
    ) {

        if (event.getConnectionState() != ConnectionState.PLAY) {
            return;
        }
        final ConnectionDriver driver = capture.driver(event.getUser(), event.getPlayer());
        if (driver == null) {
            return;
        }
        final PacketWrapper<?> previous = event.getLastUsedWrapper();
        try {
            InboundRecorder.record(driver, event);
        } catch (final RuntimeException | LinkageError failure) {
            driver.capture().gap(GapReason.DECODE, 1);
            capture.failed(String.valueOf(event.getPacketType()), failure);
        } finally {
            event.setLastUsedWrapper(previous);
        }

    }

    @Override
    public void onPacketSend(
            final @NotNull PacketSendEvent event
    ) {

        if (event.getConnectionState() != ConnectionState.PLAY || event.isCancelled()) {
            return;
        }
        final ConnectionDriver driver = capture.driver(event.getUser(), event.getPlayer());
        if (driver == null) {
            return;
        }
        final PacketWrapper<?> previous = event.getLastUsedWrapper();
        try {
            OutboundRecorder.record(driver, event);
        } catch (final RuntimeException | LinkageError failure) {
            driver.capture().gap(GapReason.DECODE, 1);
            capture.failed(String.valueOf(event.getPacketType()), failure);
        } finally {
            event.setLastUsedWrapper(previous);
        }

    }

}
