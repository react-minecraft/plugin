package com.g4vrk.react.api.channel;

import com.g4vrk.react.api.channel.bind.PermissionChannelBinder;
import com.g4vrk.react.api.channel.impl.AudienceChannel;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import net.kyori.adventure.audience.Audience;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that permission binders only subscribe permitted senders, including under concurrent joins.
 */
final class PermissionChannelBinderTest {

    private static final String PERMISSION = "react.alerts.enable_on_join";

    @Test
    void subscribesOnlySendersWithThePermission() {

        final ProbeChannel channel = new ProbeChannel();
        final PermissionChannelBinder binder = new PermissionChannelBinder(PERMISSION, channel, false);
        final Sender permitted = new Sender(Set.of(PERMISSION));
        final Sender denied = new Sender(Set.of("react.alerts"));
        final Audience foreign = new Audience() { };

        binder.accept(permitted);
        binder.accept(denied);
        binder.accept(foreign);
        assertEquals(Set.of(permitted), channel.recipients());

        channel.subscribe(denied);
        binder.accept(denied);
        assertTrue(channel.recipients().contains(denied), "a keeping binder must not remove manual subscriptions");

    }

    @Test
    void removingBinderDropsSendersThatLostThePermissionAndForeignAudiences() {

        final ProbeChannel channel = new ProbeChannel();
        final PermissionChannelBinder binder = new PermissionChannelBinder(PERMISSION, channel, true);
        final Sender denied = new Sender(Set.of());
        final Audience foreign = new Audience() { };
        channel.subscribe(denied);
        channel.subscribe(foreign);

        binder.accept(denied);
        binder.accept(foreign);
        assertTrue(channel.recipients().isEmpty());

    }

    @Test
    void concurrentJoinsSubscribeEveryPermittedSenderExactlyOnce() throws Exception {

        final ProbeChannel channel = new ProbeChannel();
        final PermissionChannelBinder binder = new PermissionChannelBinder(PERMISSION, channel, true);
        final List<Sender> permitted = new ArrayList<>();
        final List<Sender> denied = new ArrayList<>();
        for (int index = 0; index < 256; index++) {
            permitted.add(new Sender(Set.of(PERMISSION)));
            denied.add(new Sender(Set.of()));
        }
        for (final Sender sender : denied) {
            channel.subscribe(sender);
        }

        final ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            final CountDownLatch start = new CountDownLatch(1);
            final List<Future<?>> tasks = new ArrayList<>();
            for (int worker = 0; worker < 8; worker++) {
                tasks.add(executor.submit(() -> {
                    start.await();
                    for (int index = 0; index < permitted.size(); index++) {
                        binder.accept(permitted.get(index));
                        binder.accept(denied.get(index));
                    }
                    return null;
                }));
            }
            start.countDown();
            for (final Future<?> task : tasks) {
                task.get(30, TimeUnit.SECONDS);
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(Set.copyOf(permitted), channel.recipients());
        for (final Sender sender : denied) {
            assertFalse(channel.recipients().contains(sender));
        }

    }

    /**
     * Channel that only tracks recipients.
     */
    private static final class ProbeChannel extends AudienceChannel<String> {

        @Override
        public void publish(final @NotNull String input) {

        }

    }

    /**
     * Sender with a fixed permission set.
     */
    private static final class Sender implements PlatformSender {

        private final Set<String> permissions;

        private Sender(
                final @NotNull Set<String> permissions
        ) {

            this.permissions = permissions;

        }

        @Override
        public @NotNull String name() {

            return "sender";

        }

        @Override
        public boolean hasPermission(
                final @NotNull String permission
        ) {

            return permissions.contains(permission);

        }

        @Override
        public @NotNull Object handle() {

            return this;

        }

    }

}
