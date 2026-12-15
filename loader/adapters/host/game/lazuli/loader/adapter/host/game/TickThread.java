package lazuli.loader.adapter.host.game;

import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The host's tick thread for its entity tracker. A mod may add an entity to the world, or take one out, from a
 * thread of its own; single player's world loops walk the entity list by index and bear that, but the tracker's
 * own state is the host's. Such a join or removal is tracked on the next tick instead, on the tick's thread, and
 * the first one of each entity class is logged with the thread's name (rule entities.tick-thread).
 */
final class TickThread {
    private volatile Host host;
    private volatile Thread owner;
    private final Queue<Runnable> later = new ConcurrentLinkedQueue<>();
    private final Set<String> told = ConcurrentHashMap.newKeySet();

    /** True when called off the tick's thread: {@code work} then runs on the next tick. */
    boolean defer(Runnable work, Object entity, String what) {
        Thread now = Thread.currentThread();
        if (owner == null || now == owner) {
            return false;
        }
        later.add(work);
        String key = entity.getClass().getName() + " " + what;
        if (told.add(key)) {
            host.log("entity " + key + " on thread " + now.getName() + ": tracked on the next tick");
        }
        return true;
    }

    /** The tick's start, on its thread: what other threads asked for runs now. */
    void tick(Host ticking) {
        host = ticking;
        owner = Thread.currentThread();
        Runnable work;
        while ((work = later.poll()) != null) {
            work.run();
        }
    }

    /** The world's entities now, by identity, read by index as the world's own loops read them. */
    /** Drops each tracked entity no longer in the world's list, read by index, as the tick's own thread sees it. */
    static void dropGone(Set<TrackedEntity> tracked, List<?> entities, java.util.function.Consumer<Object> drop) {
        Set<Object> live = live(entities);
        for (TrackedEntity t : new java.util.ArrayList<>(tracked)) {
            if (!live.contains(t.entity)) {
                drop.accept(t.entity);
            }
        }
    }

    static Set<Object> live(List<?> entities) {
        Set<Object> live = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (int i = 0; i < entities.size(); i++) {
            live.add(entities.get(i));
        }
        return live;
    }
}
