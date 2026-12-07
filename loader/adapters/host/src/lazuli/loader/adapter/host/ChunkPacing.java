package lazuli.loader.adapter.host;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Which chunks one guest gets, and when, in the original server's order: a chunk is announced
 * (the guest's client makes an empty chunk) as soon as it enters the guest's square, and its data
 * follows later, nearest first, only once the announcement left the connection's send queue and
 * while fewer than {@link #MAX_IN_FLIGHT} packets wait in the queue that chunk data shares. Chunk
 * data travels in a slower queue than the announcement; sent together, the data could overtake
 * its own announcement and land on no chunk, and the guest would keep an empty chunk there.
 */
public final class ChunkPacing {
    /** Chunk data packets the original server lets wait in a connection's queue before sending another. */
    public static final int MAX_IN_FLIGHT = 4;

    /** What the connection tells the pacing. */
    public interface Link {
        /** Whether the announcement of this chunk has left the send queue. */
        boolean announced(long key);

        /** Packets waiting in the queue chunk data shares. */
        int waiting();
    }

    /** One tick's work, each list nearest first. */
    public static final class Plan {
        public final List<Long> unload = new ArrayList<>();
        public final List<Long> announce = new ArrayList<>();
        public final List<Long> data = new ArrayList<>();
    }

    private final int radius;
    private final Set<Long> announced = new HashSet<>();
    private final Set<Long> awaitingData = new LinkedHashSet<>();

    public ChunkPacing(int radius) {
        this.radius = radius;
    }

    public static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    public static int x(long key) {
        return (int) (key >> 32);
    }

    public static int z(long key) {
        return (int) key;
    }

    /** Whether the guest's client has this chunk (announced; its data may still be on the way). */
    /** Forgets every chunk: the guest's client dropped its world. */
    public void reset() {
        announced.clear();
        awaitingData.clear();
    }

    public boolean has(long key) {
        return announced.contains(key);
    }

    /** Whether this chunk's data has gone out. */
    public boolean filled(long key) {
        return announced.contains(key) && !awaitingData.contains(key);
    }

    /**
     * For a guest in chunk ({@code cx}, {@code cz}): chunks that left the square are unloaded,
     * every chunk that entered it is announced, and up to {@code budget} announced chunks get
     * their data.
     */
    public Plan tick(int cx, int cz, int budget, Link link) {
        Plan plan = new Plan();
        for (Iterator<Long> it = announced.iterator(); it.hasNext();) {
            long k = it.next();
            if (Math.abs(x(k) - cx) > radius || Math.abs(z(k) - cz) > radius) {
                it.remove();
                awaitingData.remove(k);
                plan.unload.add(k);
            }
        }
        List<Long> square = square(cx, cz);
        for (long k : square) {
            if (announced.add(k)) {
                awaitingData.add(k);
                plan.announce.add(k);
            }
        }
        Set<Long> fresh = new HashSet<>(plan.announce);
        int waiting = link.waiting();
        for (long k : square) {
            if (plan.data.size() >= budget || waiting >= MAX_IN_FLIGHT) {
                break;
            }
            if (awaitingData.contains(k) && !fresh.contains(k) && link.announced(k)) {
                awaitingData.remove(k);
                plan.data.add(k);
                waiting++;
            }
        }
        return plan;
    }

    /** The guest's square, ring by ring from its own chunk. */
    private List<Long> square(int cx, int cz) {
        List<Long> out = new ArrayList<>();
        for (int ring = 0; ring <= radius; ring++) {
            for (int x = cx - ring; x <= cx + ring; x++) {
                for (int z = cz - ring; z <= cz + ring; z++) {
                    if (Math.max(Math.abs(x - cx), Math.abs(z - cz)) == ring) {
                        out.add(key(x, z));
                    }
                }
            }
        }
        return out;
    }
}
