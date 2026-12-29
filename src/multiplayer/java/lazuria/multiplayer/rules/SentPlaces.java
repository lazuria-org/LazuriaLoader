package lazuria.multiplayer.rules;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The block entities a world has told its guests about. A changed block needs only its own chunk's places. */
public final class SentPlaces<T> {
    private final Map<Long, Map<Long, T>> chunks = new HashMap<>();
    private final boolean separate;

    /** Keep the original single table and its removal packet order in a game without mod blocks. */
    public SentPlaces(boolean separate) {
        this.separate = separate;
    }

    private long chunk(long place) {
        return separate ? ChunkPacing.key((int) (place >> 38) >> 4, (int) (place << 26 >> 38) >> 4) : 0;
    }

    public T get(long place) {
        Map<Long, T> sent = chunks.get(chunk(place));
        return sent == null ? null : sent.get(place);
    }

    public void put(long place, T value) {
        chunks.computeIfAbsent(chunk(place), k -> new HashMap<>()).put(place, value);
    }

    public Set<Long> places(long chunk) {
        Map<Long, T> sent = chunks.get(separate ? chunk : 0L);
        return sent == null ? Collections.emptySet() : sent.keySet();
    }

    public void forget(long place) {
        Map<Long, T> sent = chunks.get(chunk(place));
        if (sent != null) {
            sent.remove(place);
        }
    }

    /** After the last watcher leaves, the next one starts with the whole chunk. */
    public void drop(long chunk) {
        if (separate) {
            chunks.remove(chunk);
        }
    }
}
