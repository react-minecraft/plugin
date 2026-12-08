package com.g4vrk.react.event;

import com.g4vrk.react.api.event.Cancellable;
import com.g4vrk.react.api.event.Event;
import com.g4vrk.react.api.event.bus.EventDispatcher;
import com.g4vrk.react.api.event.EventPriority;
import com.g4vrk.react.api.event.bus.Subscribe;
import com.g4vrk.react.api.event.bus.Subscription;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Event bus that keeps handlers sorted by priority and then by the order they were added.
 *
 * <p>Handler arrays for each posted event class, its supertypes included, are built once and dropped
 * whenever a handler is added or removed, so posting does no sorting and takes no lock.</p>
 */
public final class SimpleEventDispatcher implements EventDispatcher {

    private static final Comparator<Handler> ORDER = Comparator
            .comparingInt((final Handler handler) -> handler.priority().ordinal())
            .thenComparingLong(Handler::order);

    private final Logger logger;

    private final List<Handler> handlers = new ArrayList<>();
    private final Map<Object, List<Handler>> listeners = new IdentityHashMap<>();
    private final Map<Class<?>, Handler[]> baked = new ConcurrentHashMap<>();
    private final AtomicLong order = new AtomicLong();

    public SimpleEventDispatcher(final @NotNull Logger logger) {

        this.logger = logger;

    }

    @Override
    public void register(final @NotNull Object listener) {

        final List<Handler> registered = new ArrayList<>();

        for (final Method method : methods(listener.getClass())) {
            final Subscribe subscribe = method.getAnnotation(Subscribe.class);
            final Class<? extends Event> type = eventType(method);
            final MethodHandle handle = handle(method, listener);

            registered.add(new Handler(
                    type,
                    subscribe.priority(),
                    subscribe.ignoreCancelled(),
                    event -> invoke(handle, event),
                    order.getAndIncrement()
            ));
        }

        if (registered.isEmpty()) {
            return;
        }
        synchronized (this) {
            listeners.computeIfAbsent(listener, key -> new ArrayList<>()).addAll(registered);
            handlers.addAll(registered);
            baked.clear();
        }

    }

    private static void invoke(final @NotNull MethodHandle handle, final @NotNull Event event) {

        try {
            handle.invoke(event);
        } catch (final RuntimeException | Error exception) {
            throw exception;
        } catch (final Throwable throwable) {
            throw new IllegalStateException(throwable);
        }

    }

    @Override
    public synchronized void unregister(final @NotNull Object listener) {

        final List<Handler> registered = listeners.remove(listener);
        if (registered != null) {
            handlers.removeAll(registered);
            baked.clear();
        }

    }

    @Override
    @SuppressWarnings("unchecked")
    public <E extends Event> @NotNull Subscription subscribe(
            final @NotNull Class<E> type,
            final @NotNull EventPriority priority,
            final boolean ignoreCancelled,
            final @NotNull Consumer<? super E> handler
    ) {

        final Handler entry = new Handler(
                type,
                priority,
                ignoreCancelled,
                (Consumer<Event>) handler,
                order.getAndIncrement()
        );

        synchronized (this) {
            handlers.add(entry);
            baked.clear();
        }

        return () -> {
            synchronized (this) {
                if (handlers.remove(entry)) {
                    baked.clear();
                }
            }
        };

    }

    @Override
    public <E extends Event> @NotNull E post(final @NotNull E event) {

        Handler[] matching = baked.get(event.getClass());

        if (matching == null) {
            matching = bake(event.getClass());
        }

        for (final Handler handler : matching) {
            if (handler.ignoreCancelled() && event instanceof Cancellable cancellable && cancellable.cancelled()) {
                continue;
            }

            try {
                handler.consumer().accept(event);
            } catch (final Throwable throwable) {
                logger.error("A handler of {} failed", event.getClass().getSimpleName(), throwable);
            }
        }

        return event;

    }

    @Override
    public boolean hasListeners(
            final @NotNull Class<? extends Event> type
    ) {

        Handler[] matching = baked.get(type);
        if (matching == null) {
            matching = bake(type);
        }
        return matching.length > 0;

    }

    public synchronized void clear() {

        handlers.clear();
        listeners.clear();
        baked.clear();

    }

    private synchronized Handler @NotNull [] bake(final @NotNull Class<?> type) {

        final Handler[] existing = baked.get(type);
        if (existing != null) {
            return existing;
        }

        final List<Handler> list = new ArrayList<>();
        for (final Handler handler : handlers) {
            if (handler.type().isAssignableFrom(type)) {
                list.add(handler);
            }
        }
        list.sort(ORDER);

        final Handler[] matching = list.toArray(new Handler[0]);
        baked.put(type, matching);
        return matching;

    }

    private static @NotNull List<Method> methods(final @NotNull Class<?> type) {

        final List<Method> methods = new ArrayList<>();

        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (final Method method : current.getDeclaredMethods()) {
                if (method.isAnnotationPresent(Subscribe.class) && !method.isBridge() && !method.isSynthetic()) {
                    methods.add(method);
                }
            }
        }

        return methods;

    }

    @SuppressWarnings("unchecked")
    private static @NotNull Class<? extends Event> eventType(final @NotNull Method method) {

        final Class<?>[] parameters = method.getParameterTypes();

        if (parameters.length != 1 || !Event.class.isAssignableFrom(parameters[0])) {
            throw new IllegalArgumentException(
                    method + " must take exactly one parameter that extends " + Event.class.getName()
            );
        }

        if (Modifier.isStatic(method.getModifiers())) {
            throw new IllegalArgumentException(method + " must not be static");
        }

        return (Class<? extends Event>) parameters[0];

    }

    private static @NotNull MethodHandle handle(final @NotNull Method method, final @NotNull Object listener) {

        try {
            method.setAccessible(true);
            return MethodHandles.lookup().unreflect(method).bindTo(listener);
        } catch (final ReflectiveOperationException | RuntimeException exception) {
            throw new IllegalArgumentException("Cannot access " + method, exception);
        }

    }

    /**
     * A handler ordered by priority and registration sequence.
     */
    private record Handler(
            @NotNull Class<?> type,
            @NotNull EventPriority priority,
            boolean ignoreCancelled,
            @NotNull Consumer<Event> consumer,
            long order
    ) {

    }

}
