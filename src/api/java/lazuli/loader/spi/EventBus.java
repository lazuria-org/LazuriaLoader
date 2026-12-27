package lazuli.loader.spi;

/** The single bus for lifecycle and game events. */
public interface EventBus {
    /** Handles one event. */
    interface Listener {
        void handle(Event event);
    }

    /**
     * Subscribes to an event id. Listeners run by priority ascending, then registration order. A
     * hook site is injected only when its id has a listener before the core seals, so subscribe
     * in {@link Adapter#configure}.
     */
    void on(String id, int priority, Listener listener);

    /**
     * Fires an event and returns it after every listener ran. Adapter-local ids are
     * {@code <adapter>.<name>}.
     */
    Event fire(String id, Object... args);

    /** Whether any listener is subscribed to the id. */
    boolean hasListeners(String id);
}
