package com.g4vrk.react.bukkit.capture;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.attribute.Attributes;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.entity.type.EntityType;
import com.github.retrooper.packetevents.protocol.entity.type.EntityTypes;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.world.dimension.DimensionType;
import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.github.retrooper.packetevents.protocol.world.states.type.StateTypes;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerAcknowledgeBlockChanges;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityPositionSync;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerExplosion;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerJoinGame;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerMultiBlockChange;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerPlayerPositionAndLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRespawn;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetPassengers;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnLivingEntity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnPlayer;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAttributes;
import io.netty.buffer.ByteBuf;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Records what a client is sent: its targets come only from these packets. Packets about
 * entities outside the table are skipped after reading their id.
 */
final class OutboundRecorder {

    private static final int POSE_INDEX = 6;

    private OutboundRecorder() {

    }

    static void record(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event
    ) {

        final PacketTypeCommon type = event.getPacketType();

        if (type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE
                || type == PacketType.Play.Server.ENTITY_RELATIVE_MOVE_AND_ROTATION) {
            relativeMove(driver.capture(), (ByteBuf) event.getByteBuf());
        } else if (type == PacketType.Play.Server.ENTITY_TELEPORT) {
            teleport(driver.capture(), event);
        } else if (type == PacketType.Play.Server.ENTITY_POSITION_SYNC) {
            sync(driver.capture(), event);
        } else if (type == PacketType.Play.Server.ENTITY_METADATA) {
            metadata(driver.capture(), event);
        } else if (type == PacketType.Play.Server.UPDATE_ATTRIBUTES) {
            attributes(driver.capture(), event);
        } else if (type == PacketType.Play.Server.ENTITY_STATUS) {
            status(driver, event);
        } else if (type == PacketType.Play.Server.ENTITY_VELOCITY) {
            velocity(driver, event);
        } else if (!entities(driver, event, type) && !world(driver, event, type)) {
            self(driver, event, type);
        }

    }

    private static boolean entities(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event,
            final @NotNull PacketTypeCommon type
    ) {

        final ConnectionCapture capture = driver.capture();

        if (type == PacketType.Play.Server.SPAWN_ENTITY) {
            final WrapperPlayServerSpawnEntity packet = new WrapperPlayServerSpawnEntity(event);
            spawn(driver, event, packet.getEntityId(), packet.getEntityType(), packet.getPosition());
        } else if (type == PacketType.Play.Server.SPAWN_LIVING_ENTITY) {
            final WrapperPlayServerSpawnLivingEntity packet = new WrapperPlayServerSpawnLivingEntity(event);
            spawn(driver, event, packet.getEntityId(), packet.getEntityType(), packet.getPosition());
        } else if (type == PacketType.Play.Server.SPAWN_PLAYER) {
            final WrapperPlayServerSpawnPlayer packet = new WrapperPlayServerSpawnPlayer(event);
            spawn(driver, event, packet.getEntityId(), EntityTypes.PLAYER, packet.getPosition());
        } else if (type == PacketType.Play.Server.DESTROY_ENTITIES) {
            for (final int entity : new WrapperPlayServerDestroyEntities(event).getEntityIds()) {
                capture.destroy(entity);
            }
        } else if (type == PacketType.Play.Server.SET_PASSENGERS) {
            final WrapperPlayServerSetPassengers packet = new WrapperPlayServerSetPassengers(event);
            capture.targets().passengers(packet.getEntityId(), packet.getPassengers());
        } else {
            return false;
        }
        return true;

    }

    private static boolean world(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event,
            final @NotNull PacketTypeCommon type
    ) {

        final ConnectionCapture capture = driver.capture();

        if (type == PacketType.Play.Server.JOIN_GAME) {
            final String name = new WrapperPlayServerJoinGame(event).getWorldName();
            enter(driver, event, name, true);
        } else if (type == PacketType.Play.Server.RESPAWN) {
            final String name = new WrapperPlayServerRespawn(event).getWorldName().orElse(null);
            enter(driver, event, name, false);
        } else if (type == PacketType.Play.Server.CHUNK_DATA) {
            final ByteBuf buffer = (ByteBuf) event.getByteBuf();
            final int index = buffer.readerIndex();
            driver.chunkSent(buffer.getInt(index), buffer.getInt(index + 4));
        } else if (type == PacketType.Play.Server.BLOCK_CHANGE) {
            if (capture.recording()) {
                final WrapperPlayServerBlockChange packet = new WrapperPlayServerBlockChange(event);
                final Vector3i block = packet.getBlockPosition();
                block(driver, block.getX(), block.getY(), block.getZ(), packet.getBlockId());
            }
        } else if (type == PacketType.Play.Server.MULTI_BLOCK_CHANGE) {
            if (capture.recording()) {
                final WrapperPlayServerMultiBlockChange packet = new WrapperPlayServerMultiBlockChange(event);
                for (final WrapperPlayServerMultiBlockChange.EncodedBlock block : packet.getBlocks()) {
                    block(driver, block.getX(), block.getY(), block.getZ(), block.getBlockId());
                }
            }
        } else {
            return false;
        }
        return true;

    }

    private static void self(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event,
            final @NotNull PacketTypeCommon type
    ) {

        final ConnectionCapture capture = driver.capture();

        if (type == PacketType.Play.Server.BUNDLE) {
            capture.bundle();
        } else if (type == PacketType.Play.Server.PLAYER_POSITION_AND_LOOK) {
            final WrapperPlayServerPlayerPositionAndLook packet = new WrapperPlayServerPlayerPositionAndLook(event);
            final Vector3d position = packet.getPosition();
            SimpleEvent.teleport(
                    capture,
                    packet.getTeleportId(),
                    position.getX(),
                    position.getY(),
                    position.getZ(),
                    packet.getYaw(),
                    packet.getPitch(),
                    packet.getRelativeFlags().getFullMask()
            );
        } else if (type == PacketType.Play.Server.HELD_ITEM_CHANGE) {
            capture.slot(false, new WrapperPlayServerHeldItemChange(event).getSlot());
            driver.slotChanged();
        } else if (!capture.recording()) {
            return;
        } else if (type == PacketType.Play.Server.EXPLOSION) {
            explosion(capture, new WrapperPlayServerExplosion(event));
        } else if (type == PacketType.Play.Server.ACKNOWLEDGE_BLOCK_CHANGES) {
            SimpleEvent.blockAck(capture, new WrapperPlayServerAcknowledgeBlockChanges(event).getSequence());
        } else if (type == PacketType.Play.Server.CLOSE_WINDOW) {
            final int window = new WrapperPlayServerCloseWindow(event).getWindowId();
            SimpleEvent.windowClose(capture, false, window, false);
        }

    }

    private static void spawn(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event,
            final int entity,
            final @NotNull EntityType type,
            final @NotNull Vector3d position
    ) {

        final ConnectionCapture capture = driver.capture();
        final boolean crystal = type == EntityTypes.END_CRYSTAL;
        final boolean mob = !crystal && type != EntityTypes.PLAYER && type != EntityTypes.MANNEQUIN;
        final boolean wanted = !mob || capture.request().mobs() && EntityTypes.isTypeInstanceOf(type, EntityTypes.LIVINGENTITY);
        if (!wanted || driver.self(entity) || !capture.finite(position.getX(), position.getY(), position.getZ())) {
            return;
        }
        final Target target = new Target(entity, type.getName().toString(), crystal, mob);
        target.x = position.getX();
        target.y = position.getY();
        target.z = position.getZ();
        if (capture.spawn(target)) {
            driver.markAfter(event, ConnectionCapture.MARKER_SPAWN);
        }

    }

    private static void relativeMove(
            final @NotNull ConnectionCapture capture,
            final @NotNull ByteBuf buffer
    ) {

        int index = buffer.readerIndex();
        int entity = 0;
        byte part;
        int shift = 0;
        do {
            part = buffer.getByte(index++);
            entity |= (part & 0x7F) << shift;
            shift += 7;
        } while (part < 0 && shift < 35);

        final Target target = capture.targets().get(entity);
        if (target != null) {
            capture.targets().move(
                    target,
                    buffer.getShort(index),
                    buffer.getShort(index + 2),
                    buffer.getShort(index + 4)
            );
        }

    }

    /**
     * @return the target whose id starts the packet, or {@code null}
     */
    private static @Nullable Target tracked(
            final @NotNull ConnectionCapture capture,
            final @NotNull PacketSendEvent event
    ) {

        return capture.targets().get(leadingVarInt((ByteBuf) event.getByteBuf()));

    }

    private static int leadingVarInt(
            final @NotNull ByteBuf buffer
    ) {

        int index = buffer.readerIndex();
        int value = 0;
        int shift = 0;
        byte part;
        do {
            part = buffer.getByte(index++);
            value |= (part & 0x7F) << shift;
            shift += 7;
        } while (part < 0 && shift < 35);
        return value;

    }

    private static void teleport(
            final @NotNull ConnectionCapture capture,
            final @NotNull PacketSendEvent event
    ) {

        final Target target = tracked(capture, event);
        if (target != null) {
            final WrapperPlayServerEntityTeleport packet = new WrapperPlayServerEntityTeleport(event);
            final Vector3d position = packet.getPosition();
            capture.targets().relocate(
                    target,
                    position.getX(),
                    position.getY(),
                    position.getZ(),
                    packet.getRelativeFlags().getFullMask()
            );
        }

    }

    private static void sync(
            final @NotNull ConnectionCapture capture,
            final @NotNull PacketSendEvent event
    ) {

        final Target target = tracked(capture, event);
        if (target != null) {
            final Vector3d position = new WrapperPlayServerEntityPositionSync(event).getValues().getPosition();
            capture.targets().relocate(target, position.getX(), position.getY(), position.getZ(), 0);
        }

    }

    private static void metadata(
            final @NotNull ConnectionCapture capture,
            final @NotNull PacketSendEvent event
    ) {

        final Target target = tracked(capture, event);
        if (target == null) {
            return;
        }
        for (final EntityData<?> data : new WrapperPlayServerEntityMetadata(event).getEntityMetadata()) {
            if (data.getIndex() == POSE_INDEX && data.getValue() instanceof EntityPose pose) {
                capture.targets().pose(target, pose.ordinal());
            }
        }

    }

    private static void attributes(
            final @NotNull ConnectionCapture capture,
            final @NotNull PacketSendEvent event
    ) {

        final Target target = tracked(capture, event);
        if (target == null) {
            return;
        }
        final WrapperPlayServerUpdateAttributes packet = new WrapperPlayServerUpdateAttributes(event);
        for (final WrapperPlayServerUpdateAttributes.Property property : packet.getProperties()) {
            if (property.getAttribute() == Attributes.SCALE) {
                capture.targets().scale(target, (float) property.calcValue());
            }
        }

    }

    private static void status(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event
    ) {

        final ByteBuf buffer = (ByteBuf) event.getByteBuf();
        final int index = buffer.readerIndex();
        final int entity = buffer.getInt(index);
        final int status = buffer.getByte(index + 4) & 0xFF;
        if (driver.capture().status(entity, driver.self(entity), status)) {
            driver.markAfter(event, ConnectionCapture.MARKER_TOTEM);
        }

    }

    private static void velocity(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event
    ) {

        if (driver.capture().recording() && driver.self(leadingVarInt((ByteBuf) event.getByteBuf()))) {
            final Vector3d velocity = new WrapperPlayServerEntityVelocity(event).getVelocity();
            SimpleEvent.knockback(driver.capture(), velocity.getX(), velocity.getY(), velocity.getZ());
        }

    }

    private static void explosion(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayServerExplosion packet
    ) {

        final Vector3d knockback = packet.getKnockback();
        final Vector3f motion = packet.getPlayerMotion();
        if (knockback != null) {
            SimpleEvent.knockback(capture, knockback.getX(), knockback.getY(), knockback.getZ());
        } else if (motion != null) {
            SimpleEvent.knockback(capture, motion.getX(), motion.getY(), motion.getZ());
        }

    }

    private static void enter(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketSendEvent event,
            final @Nullable String name,
            final boolean joined
    ) {

        final DimensionType dimension = event.getUser().getDimensionType();
        driver.world(
                dimension.getName().toString(),
                dimension.getMinY(),
                dimension.getHeight(),
                name,
                joined
        );

    }

    private static void block(
            final @NotNull ConnectionDriver driver,
            final int x,
            final int y,
            final int z,
            final int id
    ) {

        final ConnectionCapture capture = driver.capture();
        final BlockSnapshot volume = capture.volume();
        final boolean inside = capture.active() && volume != null && volume.contains(x, y, z);
        final boolean nearby = capture.distanceSquared(x + 0.5D, y + 0.5D, z + 0.5D) <= TargetTable.RANGE * TargetTable.RANGE;
        if (!inside && !nearby) {
            return;
        }
        final WrappedBlockState state = WrappedBlockState.getByGlobalId(
                PacketEvents.getAPI().getServerManager().getVersion().toClientVersion(),
                id,
                false
        );
        if (nearby && state.getType() == StateTypes.RESPAWN_ANCHOR) {
            driver.anchorSeen();
        }
        if (inside) {
            capture.blockChange(x, y, z, BlockSnapshot.canonical(state.toString()));
        }

    }

}
