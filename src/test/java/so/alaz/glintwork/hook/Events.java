package so.alaz.glintwork.hook;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.jspecify.annotations.Nullable;

/**
 * Passes an event to listeners as the server does: by priority, and at one priority in the order the listeners
 * were added. A handler that ignores cancelled events is skipped while the event is cancelled. A handler that
 * throws does not stop the later ones, as on the server. A handler that fails because a class cannot load without
 * a running server, such as {@code org.bukkit.Sound}, is written down in {@link #needsServer}; anything else a
 * handler throws is thrown once every handler ran, the first failure with the later ones suppressed. An event first
 * goes to {@link #first}, such as the listeners of the menus of a {@code MenuTesting}, which cancel at their lowest
 * priority.
 */
final class Events {

    private final List<Listener> listeners = new ArrayList<>();
    final List<String> needsServer = new ArrayList<>();
    Consumer<Event> first = event -> { };

    private record Handler(Listener listener, Method method, EventHandler rule) {
    }

    /** Adds {@code listener} after the ones added before. */
    void add(Listener listener) {
        listeners.add(listener);
    }

    /** Adds {@code listener} just before {@code next}, which was added before. */
    void addBefore(Listener next, Listener listener) {
        int at = listeners.indexOf(next);
        if (at < 0) {
            throw new IllegalArgumentException("not added: " + next);
        }
        listeners.add(at, listener);
    }

    /** Passes {@code event} to {@link #first} and then to the listeners. */
    <E extends Event> E post(E event) {
        first.accept(event);
        List<Handler> handlers = new ArrayList<>();
        for (Listener listener : listeners) {
            Arrays.stream(listener.getClass().getMethods())
                .filter(method -> method.isAnnotationPresent(EventHandler.class) && method.getParameterCount() == 1
                    && method.getParameterTypes()[0].isInstance(event))
                .sorted(Comparator.comparing(Method::getName))
                .forEach(method -> handlers.add(new Handler(listener, method,
                    method.getAnnotation(EventHandler.class))));
        }
        handlers.sort(Comparator.comparing(handler -> handler.rule().priority()));
        @Nullable Throwable failed = null;
        for (Handler handler : handlers) {
            if (handler.rule().ignoreCancelled() && event instanceof Cancellable cancellable
                && cancellable.isCancelled()) {
                continue;
            }
            try {
                handler.method().invoke(handler.listener(), event);
            } catch (InvocationTargetException thrown) {
                Throwable cause = thrown.getCause();
                if (cause instanceof NoClassDefFoundError || cause instanceof ExceptionInInitializerError) {
                    needsServer.add(handler.listener().getClass().getSimpleName() + "." + handler.method().getName());
                } else if (failed == null) {
                    failed = cause;
                } else if (cause != failed) {
                    failed.addSuppressed(cause);
                }
            } catch (IllegalAccessException refused) {
                throw new IllegalStateException(refused);
            }
        }
        if (failed instanceof RuntimeException failure) {
            throw failure;
        }
        if (failed instanceof Error error) {
            throw error;
        }
        if (failed != null) {
            throw new IllegalStateException(failed);
        }
        return event;
    }
}
