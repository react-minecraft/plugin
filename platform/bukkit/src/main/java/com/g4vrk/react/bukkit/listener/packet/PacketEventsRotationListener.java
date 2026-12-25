package com.g4vrk.react.bukkit.listener.packet;

import com.g4vrk.react.platform.listener.CoreListenerCallback;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.ConnectionState;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * Forwards valid PacketEvents rotation packets into React's core callbacks.
 */
@ApiStatus.Internal
public final class PacketEventsRotationListener extends PacketListenerAbstract {

    private final CoreListenerCallback callbacks;

    public PacketEventsRotationListener(
            final @NotNull CoreListenerCallback callbacks
    ) {

        this.callbacks = callbacks;

    }

    @Override
    public void onPacketReceive(
            final @NotNull PacketReceiveEvent event
    ) {

        if (event.getConnectionState() != ConnectionState.PLAY) {
            return;
        }

        final @NotNull PacketTypeCommon type = event.getPacketType();
        if (type != PacketType.Play.Client.PLAYER_ROTATION && type != PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            return;
        }

        final @Nullable User user = event.getUser();
        final @Nullable UUID playerId = user == null ? null : user.getUUID();
        if (playerId == null) {
            return;
        }

        final @Nullable PacketWrapper<?> previous = event.getLastUsedWrapper();
        final Location location;
        try {
            location = new WrapperPlayClientPlayerFlying(event).getLocation();
        } catch (final RuntimeException ignored) {
            return;
        } finally {
            event.setLastUsedWrapper(previous);
        }

        callbacks.onRotation(playerId, location.getYaw(), location.getPitch());

    }

}
