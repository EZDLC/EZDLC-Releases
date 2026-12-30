package ezdlc.events.api;

import ezdlc.events.api.events.Event;
import ezdlc.events.api.events.EventStoppable;
import lombok.extern.slf4j.Slf4j;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;

@Slf4j
public class EventManager {
    private static final Map<Class<? extends Event>, Handler[]> REGISTRY = new ConcurrentHashMap<>();
    private static final Handler[] EMPTY_HANDLERS = new Handler[0];
    private static final Object REGISTRATION_LOCK = new Object();
    private static final ExecutorService ASYNC_EXECUTOR = Executors.newCachedThreadPool();

    private EventManager() {}

    @FunctionalInterface
    private interface EventInvoker {
        void invoke(Event event) throws Throwable;
    }

    private record Handler(Object source, Method target, byte priority, EventInvoker invoker) {}

    public static void register(Object listener) {
        for (Method method : listener.getClass().getDeclaredMethods()) {
            if (!isValidHandler(method)) continue;
            registerMethod(method, listener);
        }
    }

    public static void register(Object listener, Class<? extends Event> eventType) {
        for (Method method : listener.getClass().getDeclaredMethods()) {
            if (!isValidHandler(method, eventType)) continue;
            registerMethod(method, listener);
        }
    }

    private static void registerMethod(Method method, Object listener) {
        @SuppressWarnings("unchecked")
        Class<? extends Event> eventType = (Class<? extends Event>) method.getParameterTypes()[0];

        EventHandler annotation = method.getAnnotation(EventHandler.class);
        if (annotation == null) return;

        if (!method.canAccess(listener)) {
            method.setAccessible(true);
        }

        EventInvoker invoker = createInvoker(method, listener);
        Handler handler = new Handler(listener, method, annotation.value(), invoker);

        synchronized (REGISTRATION_LOCK) {
            Handler[] current = REGISTRY.getOrDefault(eventType, EMPTY_HANDLERS);
            for (int i = 0; i < current.length; i++) {
                if (current[i].source() == listener && current[i].target().equals(method)) {
                    return;
                }
            }
            Handler[] next = Arrays.copyOf(current, current.length + 1);
            next[current.length] = handler;
            Arrays.sort(next, Comparator.comparingInt(Handler::priority));
            REGISTRY.put(eventType, next);
        }
    }

    private static EventInvoker createInvoker(Method method, Object listener) {
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(method.getDeclaringClass(), MethodHandles.lookup());
            MethodHandle handle = lookup.unreflect(method).bindTo(listener);
            return event -> handle.invoke(event);
        } catch (Throwable t) {
            return event -> method.invoke(listener, event);
        }
    }

    public static void unregister(Object listener) {
        synchronized (REGISTRATION_LOCK) {
            Iterator<Map.Entry<Class<? extends Event>, Handler[]>> it = REGISTRY.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Class<? extends Event>, Handler[]> entry = it.next();
                Handler[] current = entry.getValue();
                int remainingCount = 0;
                for (int i = 0; i < current.length; i++) {
                    if (current[i].source() != listener) {
                        remainingCount++;
                    }
                }
                if (remainingCount == 0) {
                    it.remove();
                } else if (remainingCount < current.length) {
                    Handler[] next = new Handler[remainingCount];
                    int idx = 0;
                    for (int i = 0; i < current.length; i++) {
                        if (current[i].source() != listener) {
                            next[idx++] = current[i];
                        }
                    }
                    entry.setValue(next);
                }
            }
        }
    }

    public static void unregister(Object listener, Class<? extends Event> eventType) {
        synchronized (REGISTRATION_LOCK) {
            Handler[] current = REGISTRY.get(eventType);
            if (current == null) return;

            int remainingCount = 0;
            for (int i = 0; i < current.length; i++) {
                if (current[i].source() != listener) {
                    remainingCount++;
                }
            }
            if (remainingCount == 0) {
                REGISTRY.remove(eventType);
            } else if (remainingCount < current.length) {
                Handler[] next = new Handler[remainingCount];
                int idx = 0;
                for (int i = 0; i < current.length; i++) {
                    if (current[i].source() != listener) {
                        next[idx++] = current[i];
                    }
                }
                REGISTRY.put(eventType, next);
            }
        }
    }

    public static <T extends Event> T callEvent(T event) {
        Handler[] handlers = REGISTRY.get(event.getClass());
        if (handlers == null) return event;

        if (event instanceof EventStoppable stoppable) {
            for (int i = 0; i < handlers.length; i++) {
                try {
                    handlers[i].invoker().invoke(event);
                } catch (Throwable e) {
                    log.error("Error in stoppable event handler for {}", event.getClass().getSimpleName(), e);
                }
                if (stoppable.isStopped()) break;
            }
        } else {
            for (int i = 0; i < handlers.length; i++) {
                try {
                    handlers[i].invoker().invoke(event);
                } catch (Throwable e) {
                    log.error("Error in event handler for {}", event.getClass().getSimpleName(), e);
                }
            }
        }
        return event;
    }

    public static <T extends Event> void callEventAsync(T event) {
        ASYNC_EXECUTOR.submit(() -> callEvent(event));
    }

    public static void shutdown() {
        ASYNC_EXECUTOR.shutdown();
        synchronized (REGISTRATION_LOCK) {
            REGISTRY.clear();
        }
    }

    private static boolean isValidHandler(Method method) {
        return method.getParameterCount() == 1
                && Event.class.isAssignableFrom(method.getParameterTypes()[0])
                && method.isAnnotationPresent(EventHandler.class);
    }

    private static boolean isValidHandler(Method method, Class<? extends Event> eventType) {
        return isValidHandler(method) && method.getParameterTypes()[0].equals(eventType);
    }
}