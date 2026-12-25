package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureSignal;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3f;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAnimation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientAttack;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientCloseWindow;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientEntityAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientHeldItemChange;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerInput;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientTeleportConfirm;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientUseItem;
import org.jetbrains.annotations.NotNull;

/**
 * Records what a client sends. Packets another listener cancelled are recorded with a flag.
 */
final class InboundRecorder {

    private InboundRecorder() {

    }

    static void record(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketReceiveEvent event
    ) {

        final ConnectionCapture capture = driver.capture();
        final PacketTypeCommon type = event.getPacketType();
        final boolean cancelled = event.isCancelled();

        if (WrapperPlayClientPlayerFlying.isFlying(type)) {
            movement(capture, new WrapperPlayClientPlayerFlying(event), cancelled);
        } else if (type == PacketType.Play.Client.HELD_ITEM_CHANGE) {
            capture.slot(cancelled, new WrapperPlayClientHeldItemChange(event).getSlot());
            driver.slotChanged();
        } else if (capture.recording()) {
            action(driver, event, type, cancelled);
        }

    }

    private static void movement(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayClientPlayerFlying packet,
            final boolean cancelled
    ) {

        final Location location = packet.getLocation();
        capture.movement(
                cancelled,
                packet.hasPositionChanged(),
                location.getX(),
                location.getY(),
                location.getZ(),
                packet.hasRotationChanged(),
                location.getYaw(),
                location.getPitch(),
                packet.isOnGround(),
                packet.isHorizontalCollision()
        );

    }

    private static void action(
            final @NotNull ConnectionDriver driver,
            final @NotNull PacketReceiveEvent event,
            final @NotNull PacketTypeCommon type,
            final boolean cancelled
    ) {

        final ConnectionCapture capture = driver.capture();

        if (type == PacketType.Play.Client.CLIENT_TICK_END) {
            SimpleEvent.tickEnd(capture, cancelled);
        } else if (type == PacketType.Play.Client.PLAYER_INPUT && driver.has(CaptureSignal.INPUT)) {
            input(capture, new WrapperPlayClientPlayerInput(event), cancelled);
        } else if (type == PacketType.Play.Client.ATTACK) {
            capture.attack(cancelled, new WrapperPlayClientAttack(event).getEntityId());
        } else if (type == PacketType.Play.Client.INTERACT_ENTITY) {
            interact(capture, new WrapperPlayClientInteractEntity(event), cancelled);
        } else if (type == PacketType.Play.Client.ANIMATION) {
            SimpleEvent.swing(capture, cancelled, new WrapperPlayClientAnimation(event).getHand().ordinal());
        } else if (type == PacketType.Play.Client.PUNCH) {
            SimpleEvent.swing(capture, cancelled, 0);
        } else if (type == PacketType.Play.Client.USE_ITEM) {
            useItem(driver, new WrapperPlayClientUseItem(event), cancelled);
        } else if (type == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            placement(driver, new WrapperPlayClientPlayerBlockPlacement(event), cancelled);
        } else if (type == PacketType.Play.Client.PLAYER_DIGGING) {
            digging(capture, new WrapperPlayClientPlayerDigging(event), cancelled);
        } else if (type == PacketType.Play.Client.CLICK_WINDOW) {
            click(capture, new WrapperPlayClientClickWindow(event), cancelled);
        } else if (type == PacketType.Play.Client.CLOSE_WINDOW) {
            final int window = new WrapperPlayClientCloseWindow(event).getWindowId();
            SimpleEvent.windowClose(capture, cancelled, window, true);
        } else if (type == PacketType.Play.Client.ENTITY_ACTION) {
            final int action = new WrapperPlayClientEntityAction(event).getAction().ordinal();
            SimpleEvent.playerAction(capture, cancelled, action);
        } else if (type == PacketType.Play.Client.TELEPORT_CONFIRM) {
            final int teleport = new WrapperPlayClientTeleportConfirm(event).getTeleportId();
            SimpleEvent.teleportConfirm(capture, cancelled, teleport);
        }

    }

    private static void input(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayClientPlayerInput packet,
            final boolean cancelled
    ) {

        final int keys = (packet.isForward() ? 1 : 0)
                | (packet.isBackward() ? 2 : 0)
                | (packet.isLeft() ? 4 : 0)
                | (packet.isRight() ? 8 : 0)
                | (packet.isJump() ? 16 : 0)
                | (packet.isShift() ? 32 : 0)
                | (packet.isSprint() ? 64 : 0);
        SimpleEvent.input(capture, cancelled, keys);

    }

    private static void interact(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayClientInteractEntity packet,
            final boolean cancelled
    ) {

        if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
            capture.attack(cancelled, packet.getEntityId());
            return;
        }
        final Vector3f target = packet.getTarget().orElse(null);
        SimpleEvent.interact(
                capture,
                cancelled,
                packet.getEntityId(),
                packet.getHand().ordinal(),
                target == null ? null : new float[]{target.getX(), target.getY(), target.getZ()}
        );

    }

    private static void useItem(
            final @NotNull ConnectionDriver driver,
            final @NotNull WrapperPlayClientUseItem packet,
            final boolean cancelled
    ) {

        final boolean rotation = driver.has(CaptureSignal.USE_ROTATION);
        SimpleEvent.useItem(
                driver.capture(),
                cancelled,
                packet.getHand().ordinal(),
                packet.getSequence(),
                rotation,
                rotation ? packet.getYaw() : 0.0F,
                rotation ? packet.getPitch() : 0.0F
        );

    }

    private static void placement(
            final @NotNull ConnectionDriver driver,
            final @NotNull WrapperPlayClientPlayerBlockPlacement packet,
            final boolean cancelled
    ) {

        final Vector3i block = packet.getBlockPosition();
        final Vector3f cursor = packet.getCursorPosition();
        final int hand = packet.getHand().ordinal();
        if (driver.holdsAnchor(hand)) {
            driver.anchorSeen();
        }
        SimpleEvent.placement(
                driver.capture(),
                cancelled,
                block.getX(),
                block.getY(),
                block.getZ(),
                packet.getFaceId(),
                cursor.getX(),
                cursor.getY(),
                cursor.getZ(),
                hand,
                packet.getInsideBlock().orElse(false),
                packet.getSequence()
        );

    }

    private static void digging(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayClientPlayerDigging packet,
            final boolean cancelled
    ) {

        final Vector3i block = packet.getBlockPosition();
        SimpleEvent.digging(
                capture,
                cancelled,
                packet.getAction().ordinal(),
                block.getX(),
                block.getY(),
                block.getZ(),
                packet.getBlockFaceId(),
                packet.getSequence()
        );

    }

    private static void click(
            final @NotNull ConnectionCapture capture,
            final @NotNull WrapperPlayClientClickWindow packet,
            final boolean cancelled
    ) {

        SimpleEvent.windowClick(
                capture,
                cancelled,
                packet.getWindowId(),
                packet.getSlot(),
                packet.getButton(),
                packet.getWindowClickType().ordinal()
        );

    }

}
