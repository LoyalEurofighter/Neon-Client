package com.neonclient.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lightweight, thread-safe, priority-ordered EventBus supporting cancellation
 * and per-listener exception isolation.
 *
 * <p>Thread-safety note: Packet events arrive on Netty I/O threads while tick/render
 * events run on the Minecraft client thread. Subscriptions use concurrent structures
 * so listeners can be registered/unregistered safely from the main thread while
 * Netty dispatches events. Listeners that mutate game/module state from packet
 * events should marshal onto the client thread via {@code mc.execute(...)}.
 */
public class EventBus {
    private static final Logger LOGGER = LoggerFactory.getLogger("NeonClient/EventBus");

    private final Map<Class<?>, CopyOnWriteArrayList<ListenerEntry>> listeners = new ConcurrentHashMap<>();
    private final Map<Object, List<ListenerEntry>> ownerIndex = new ConcurrentHashMap<>();

    public synchronized void subscribe(Object owner) {
        if (owner == null || ownerIndex.containsKey(owner)) {
            return;
        }

        List<ListenerEntry> owned = new ArrayList<>();
        Class<?> clazz = owner.getClass();
        MethodHandles.Lookup lookup = MethodHandles.lookup();

        while (clazz != null && clazz != Object.class) {
            for (Method method : clazz.getDeclaredMethods()) {
                EventHandler annotation = method.getAnnotation(EventHandler.class);
                if (annotation == null) {
                    continue;
                }
                if (method.getParameterCount() != 1) {
                    throw new IllegalArgumentException(
                            "@EventHandler method " + clazz.getName() + "#" + method.getName()
                                    + " must take exactly 1 parameter");
                }

                Class<?> eventType = method.getParameterTypes()[0];
                try {
                    method.setAccessible(true);
                    MethodHandle handle = lookup.unreflect(method).bindTo(owner);
                    ListenerEntry entry = new ListenerEntry(
                            owner,
                            eventType,
                            annotation.priority(),
                            annotation.receiveCancelled(),
                            handle,
                            clazz.getSimpleName() + "#" + method.getName()
                    );
                    owned.add(entry);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("Failed to bind @EventHandler " + method, e);
                }
            }
            clazz = clazz.getSuperclass();
        }

        if (owned.isEmpty()) {
            return;
        }

        ownerIndex.put(owner, owned);
        for (ListenerEntry entry : owned) {
            CopyOnWriteArrayList<ListenerEntry> list =
                    listeners.computeIfAbsent(entry.eventType, k -> new CopyOnWriteArrayList<>());
            List<ListenerEntry> sorted = new ArrayList<>(list);
            sorted.add(entry);
            sorted.sort(Comparator.comparingInt((ListenerEntry e) -> e.priority.getWeight()).reversed());
            list.clear();
            list.addAll(sorted);
        }
    }

    public synchronized void unsubscribe(Object owner) {
        if (owner == null) {
            return;
        }
        List<ListenerEntry> owned = ownerIndex.remove(owner);
        if (owned == null) {
            return;
        }
        for (ListenerEntry entry : owned) {
            CopyOnWriteArrayList<ListenerEntry> list = listeners.get(entry.eventType);
            if (list != null) {
                list.remove(entry);
                if (list.isEmpty()) {
                    listeners.remove(entry.eventType);
                }
            }
        }
    }

    public boolean isSubscribed(Object owner) {
        return owner != null && ownerIndex.containsKey(owner);
    }

    public <T extends Event> T post(T event) {
        if (event == null) {
            return null;
        }
        CopyOnWriteArrayList<ListenerEntry> list = listeners.get(event.getClass());
        if (list == null || list.isEmpty()) {
            return event;
        }

        CancellableEvent cancellable = (event instanceof CancellableEvent c) ? c : null;
        for (ListenerEntry entry : list) {
            if (cancellable != null && cancellable.isCancelled() && !entry.receiveCancelled) {
                continue;
            }
            try {
                entry.handle.invoke(event);
            } catch (Throwable t) {
                LOGGER.error("Exception in event listener {} for {}", entry.debugName, event.getClass().getSimpleName(), t);
            }
        }
        return event;
    }

    private record ListenerEntry(
            Object owner,
            Class<?> eventType,
            EventPriority priority,
            boolean receiveCancelled,
            MethodHandle handle,
            String debugName
    ) {
    }
}
