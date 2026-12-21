package com.g4vrk.react.minestom.listener;

import net.minestom.server.MinecraftServer;
import net.minestom.server.event.Event;
import net.minestom.server.event.EventListener;
import net.minestom.server.event.EventNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.slf4j.helpers.NOPLogger;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Verifies that an extension scope wires Minestom listeners into the global handler and detaches them on close.
 */
final class MinestomExtensionListenerScopeTest {

    @BeforeAll
    static void initializeServer() {

        MinecraftServer.init();

    }

    @Test
    void deliversEventsOnlyWhileListenersAreRegistered() {

        final AtomicInteger listenerCalls = new AtomicInteger();
        final AtomicInteger nodeCalls = new AtomicInteger();
        final EventListener<ProbeEvent> listener = EventListener.of(ProbeEvent.class, event -> listenerCalls.incrementAndGet());
        final EventNode<Event> node = EventNode.all("probe");
        node.addListener(ProbeEvent.class, event -> nodeCalls.incrementAndGet());
        final MinestomExtensionListenerScope scope = new MinestomExtensionListenerScope(NOPLogger.NOP_LOGGER);

        scope.register(listener);
        scope.register(listener);
        scope.register(node);
        scope.register(node);
        scope.register(new Object());
        fire();
        assertEquals(1, listenerCalls.get());
        assertEquals(1, nodeCalls.get());

        scope.unregister(listener);
        scope.unregister(node);
        scope.unregister(new Object());
        fire();
        assertEquals(1, listenerCalls.get());
        assertEquals(1, nodeCalls.get());

        scope.register(listener);
        scope.register(node);
        fire();
        assertEquals(2, listenerCalls.get());
        assertEquals(2, nodeCalls.get());

        scope.close();
        fire();
        assertEquals(2, listenerCalls.get());
        assertEquals(2, nodeCalls.get());

    }

    @Test
    void closedScopeRejectsRegistrationAndStaysClosed() {

        final AtomicInteger calls = new AtomicInteger();
        final EventListener<ProbeEvent> listener = EventListener.of(ProbeEvent.class, event -> calls.incrementAndGet());
        final MinestomExtensionListenerScope scope = new MinestomExtensionListenerScope(NOPLogger.NOP_LOGGER);

        scope.close();
        scope.close();
        assertThrows(IllegalStateException.class, () -> scope.register(listener));
        assertDoesNotThrow(() -> scope.unregister(listener));
        fire();
        assertEquals(0, calls.get());

    }

    private static void fire() {

        MinecraftServer.getGlobalEventHandler().call(new ProbeEvent());

    }

    /**
     * Minimal event dispatched through the global Minestom event handler.
     */
    private static final class ProbeEvent implements Event {

    }

}
