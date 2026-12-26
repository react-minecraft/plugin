package com.g4vrk.react.bukkit.capture;

import com.g4vrk.react.api.rcp.capture.CaptureListener;
import com.g4vrk.react.api.rcp.capture.CaptureRequest;
import com.g4vrk.react.api.rcp.capture.CaptureSegment;
import com.g4vrk.react.api.rcp.capture.CaptureSubscription;
import com.g4vrk.react.api.rcp.capture.PacketCapture;
import com.g4vrk.react.api.rcp.player.RCPPlayer;
import com.g4vrk.react.api.rcp.player.registry.RCPPlayerRegistry;
import com.g4vrk.schedula.task.TickSchedule;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.protocol.player.User;
import io.netty.channel.Channel;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * The {@link PacketCapture} of Bukkit servers. Without a subscriber it registers no packet
 * listener and keeps no state.
 */
@ApiStatus.Internal
public final class BukkitPacketCapture implements PacketCapture {

    private static final long LOG_PERIOD = TimeUnit.MINUTES.toNanos(1L);

    private final TaskScheduler<Entity> scheduler;
    private final RCPPlayerRegistry players;
    private final Logger logger;
    private final CapturePacketListener packets = new CapturePacketListener(this);
    private final Map<User, ConnectionDriver> drivers = new ConcurrentHashMap<>();
    private final List<Subscription> subscriptions = new CopyOnWriteArrayList<>();
    private final Map<String, Long> logged = new ConcurrentHashMap<>();

    private long connections;
    private volatile @Nullable CaptureRequest request;
    private @Nullable PacketListenerCommon registered;
    private boolean closed;

    public BukkitPacketCapture(
            final @NotNull TaskScheduler<Entity> scheduler,
            final @NotNull RCPPlayerRegistry players,
            final @NotNull Logger logger
    ) {

        this.scheduler = scheduler;
        this.players = players;
        this.logger = logger;

    }

    @Override
    public synchronized @NotNull CaptureSubscription subscribe(
            final @NotNull CaptureRequest wanted,
            final @NotNull CaptureListener listener
    ) {

        if (closed) {
            throw new IllegalStateException("Packet capture is closed");
        }
        final Subscription subscription = new Subscription(wanted, listener);
        subscriptions.add(subscription);
        combine();
        if (registered == null) {
            registered = PacketEvents.getAPI().getEventManager().registerListener(packets);
        }
        return subscription;

    }

    /**
     * Ends every subscription and leaves nothing on the connections, for the shutdown of
     * the plugin.
     */
    public synchronized void close() {

        closed = true;
        subscriptions.clear();
        combine();
        unregister();
        for (final ConnectionDriver driver : drivers.values()) {
            driver.shutdown();
        }
        drivers.clear();

    }

    /**
     * @return what the subscribers ask for together, or {@code null} without subscribers
     */
    @Nullable CaptureRequest request() {

        return request;

    }

    /**
     * Finds or creates the state of a connection. Called on the event loop of the connection.
     */
    @Nullable ConnectionDriver driver(
            final @Nullable User user,
            final @Nullable Object player
    ) {

        if (request == null || user == null) {
            return null;
        }
        ConnectionDriver driver = drivers.get(user);
        if (driver == null) {
            final UUID uuid = user.getUUID();
            if (uuid == null || !(user.getChannel() instanceof Channel channel) || !channel.eventLoop().inEventLoop()) {
                return null;
            }
            synchronized (this) {
                final CaptureRequest wanted = request;
                if (wanted == null || !channel.isActive()) {
                    return null;
                }
                driver = ConnectionDriver.open(this, user, channel, uuid, ++connections, wanted);
                if (driver == null) {
                    return null;
                }
                drivers.put(user, driver);
            }
        }
        if (driver.ignored() || !driver.inEventLoop()) {
            return null;
        }
        driver.seen(player);
        return driver;

    }

    void forget(
            final @NotNull User user,
            final @NotNull ConnectionDriver driver
    ) {

        drivers.remove(user, driver);

    }

    @Nullable RCPPlayer player(
            final @NotNull UUID uuid
    ) {

        return players.get(uuid);

    }

    void onRegion(
            final @NotNull Player player,
            final @NotNull Runnable task
    ) {

        scheduler.scheduleEntity(player, task, TickSchedule.instant());

    }

    void dispatch(
            final @NotNull RCPPlayer player,
            final @NotNull CaptureSegment segment
    ) {

        for (final Subscription subscription : subscriptions) {
            try {
                subscription.listener.onSegment(player, segment);
            } catch (final RuntimeException | LinkageError failure) {
                failed("listener", failure);
            }
        }

    }

    void ended(
            final @NotNull UUID player,
            final long connection
    ) {

        for (final Subscription subscription : subscriptions) {
            try {
                subscription.listener.onEnd(player, connection);
            } catch (final RuntimeException | LinkageError failure) {
                failed("listener", failure);
            }
        }

    }

    /**
     * Logs a failure at most once per minute for each place.
     */
    void failed(
            final @NotNull String place,
            final @NotNull Throwable failure
    ) {

        final long now = System.nanoTime();
        final Long last = logged.get(place);
        if (last == null || now - last >= LOG_PERIOD) {
            logged.put(place, now);
            logger.warn("Packet capture failed: {}", place, failure);
        }

    }

    private synchronized void unsubscribe(
            final @NotNull Subscription subscription
    ) {

        if (!subscriptions.remove(subscription)) {
            return;
        }
        combine();
        if (subscriptions.isEmpty()) {
            unregister();
            drivers.forEach((user, driver) -> {
                if (driver.ignored() && drivers.remove(user, driver)) {
                    driver.shutdown();
                }
            });
        }

    }

    private void unregister() {

        final PacketListenerCommon listener = registered;
        if (listener != null) {
            registered = null;
            PacketEvents.getAPI().getEventManager().unregisterListener(listener);
        }

    }

    private void combine() {

        boolean mobs = false;
        boolean blocks = false;
        for (final Subscription subscription : subscriptions) {
            mobs |= subscription.wanted.mobs();
            blocks |= subscription.wanted.blocks();
        }
        request = subscriptions.isEmpty() ? null : new CaptureRequest(mobs, blocks);

    }

    private final class Subscription implements CaptureSubscription {

        private final CaptureRequest wanted;
        private final CaptureListener listener;

        private Subscription(
                final @NotNull CaptureRequest wanted,
                final @NotNull CaptureListener listener
        ) {

            this.wanted = wanted;
            this.listener = listener;

        }

        @Override
        public void close() {

            unsubscribe(this);

        }

    }

}
