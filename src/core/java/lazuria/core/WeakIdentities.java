package lazuria.core;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * State for the lifetime of one object. A chunk unload need not mark its machines removed, and a game object's
 * hash may change when it gets its network id. Values must never refer to the object. Used on the tick thread.
 */
public final class WeakIdentities<K, V> {
    private final ReferenceQueue<K> gone = new ReferenceQueue<>();
    private final Map<Key<K>, V> entries = new HashMap<>();

    private static final class Key<T> extends WeakReference<T> {
        private final int hash;

        Key(T object, ReferenceQueue<T> queue) {
            super(object, queue);
            hash = System.identityHashCode(object);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public boolean equals(Object other) {
            Object live = get();
            return this == other || live != null && other instanceof Key && live == ((Key<?>) other).get();
        }
    }

    private void drain() {
        for (Object key = gone.poll(); key != null; key = gone.poll()) {
            entries.remove(key);
        }
    }

    public boolean isEmpty() {
        drain();
        return entries.isEmpty();
    }

    public V get(K key) {
        return isEmpty() ? null : entries.get(new Key<>(key, null));
    }

    /** A replacement can have the very same network id as the body that left. */
    public V getOrCreate(K key, Supplier<V> make) {
        V value = get(key);
        if (value == null) {
            value = make.get();
            if (key != null) {
                put(key, value);
            }
        }
        return value;
    }

    public void put(K key, V value) {
        drain();
        entries.put(new Key<>(key, gone), value);
    }

    public void remove(K key) {
        drain();
        entries.remove(new Key<>(key, null));
    }

    public void forEachValue(java.util.function.Consumer<V> action) {
        drain();
        entries.values().forEach(action);
    }

    public void removeIf(BiPredicate<K, V> goneNow) {
        drain();
        entries.entrySet().removeIf(entry -> {
            K key = entry.getKey().get();
            return key == null || goneNow.test(key, entry.getValue());
        });
    }
}
