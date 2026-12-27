package lazuli.loader.core.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuli.loader.spi.Event;
import lazuli.loader.spi.EventBus;
import lazuli.loader.spi.LoaderException;

/**
 * The core's event bus. Listeners of an id run by priority, then registration order; the maps are
 * only looked up by id, never iterated, so hash order never reaches the game.
 */
public final class Bus {
    private static final class Entry {
        final int priority;
        final long order;
        final String adapter;
        final EventBus.Listener listener;

        Entry(int priority, long order, String adapter, EventBus.Listener listener) {
            this.priority = priority;
            this.order = order;
            this.adapter = adapter;
            this.listener = listener;
        }
    }

    private final Map<String, List<Entry>> listeners = new HashMap<>();
    private final Set<String> cancellable = new HashSet<>();
    private long registrations;
    private java.util.function.Consumer<String> late;

    /** Called with the id of every listener added from now on. */
    public void onLate(java.util.function.Consumer<String> check) {
        late = check;
    }

    /** Declares an id cancellable, as the hook surface does. */
    public void cancellable(String id) {
        cancellable.add(id);
    }

    /** The {@link EventBus} an adapter sees: its registrations carry its id. */
    public EventBus view(String adapter) {
        return new EventBus() {
            @Override
            public void on(String id, int priority, Listener listener) {
                add(adapter, id, priority, listener);
            }

            @Override
            public Event fire(String id, Object... args) {
                return Bus.this.fire(id, args);
            }

            @Override
            public boolean hasListeners(String id) {
                return Bus.this.hasListeners(id);
            }
        };
    }

    synchronized void add(String adapter, String id, int priority, EventBus.Listener listener) {
        List<Entry> list = listeners.computeIfAbsent(id, k -> new ArrayList<>());
        list.add(new Entry(priority, registrations++, adapter, listener));
        if (late != null) {
            late.accept(id);
        }
        Collections.sort(list, (a, b) -> a.priority != b.priority ? Integer.compare(a.priority, b.priority)
                : Long.compare(a.order, b.order));
    }

    public boolean hasListeners(String id) {
        List<Entry> list = listeners.get(id);
        return list != null && !list.isEmpty();
    }

    public Event fire(String id, Object... args) {
        FiredEvent event = new FiredEvent(id, args == null ? new Object[0] : args, cancellable.contains(id));
        List<Entry> list = listeners.get(id);
        if (list == null) {
            return event;
        }
        for (Entry entry : new ArrayList<>(list)) {
            try {
                entry.listener.handle(event);
            } catch (LoaderException error) {
                throw error;
            } catch (RuntimeException error) {
                throw new LoaderException("event.failed", id + " in adapter " + entry.adapter, error);
            }
        }
        return event;
    }
}
