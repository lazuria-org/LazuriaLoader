package lazuria.multiplayer.rules;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Which chunks one guest has, and when their data goes, as the official server's player manager
 * decides it. A login announces the guest's square in the official spiral from its own chunk; a
 * move of 8 blocks or more from where the square was last laid out (into another chunk) announces
 * the cells that entered it and unloads the cells that left, cell by cell along x. Every announced
 * chunk waits in one queue in announcement order; each of the guest's moves (once its client has
 * echoed its place) sends the first one's data, while fewer than {@link #MAX_IN_FLIGHT} packets wait
 * in the connection's chunk queue. A chunk's column is the truncated block coordinate shifted, as
 * there ({@code (int) x >> 4}). A chunk's data so goes at least one move after its announcement,
 * which travels in the faster queue: it cannot overtake it.
 */
public final class ChunkPacing {
    /** Chunk data packets the original server lets wait in a connection's queue before sending another. */
    public static final int MAX_IN_FLIGHT = 4;
    /** The spiral's steps: +x, +z, -x, -z. */
    private static final int[][] STEPS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};

    /** What the connection tells the pacing. */
    public interface Link {
        /** Packets waiting in the queue chunk data shares. */
        int waiting();
    }

    /** One announcement ({@code load}) or unload of a chunk, in the order they go out. */
    public static final class Step {
        public final long key;
        public final boolean load;

        Step(long key, boolean load) {
            this.key = key;
            this.load = load;
        }
    }

    private final int radius;
    /** Whether each announced chunk has its data. A field update need not search the whole login queue. */
    private final Map<Long, Boolean> announced = new HashMap<>();
    /** Announced chunks whose data has not gone out, in announcement order. */
    private final Deque<Long> awaitingData = new ArrayDeque<>();
    private boolean joined;
    private double managedX;
    private double managedZ;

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

    /** The official server's chunk column of a block coordinate. */
    public static int column(double coordinate) {
        return (int) coordinate >> 4;
    }

    /** Whether the guest's client has this chunk (announced; its data may still be on the way). */
    public boolean has(long key) {
        return announced.containsKey(index(key));
    }

    /** Whether this chunk's data has gone out. */
    public boolean filled(long key) {
        return Boolean.TRUE.equals(announced.get(index(key)));
    }

    /** How many announced chunks still wait for their data. */
    public int waitingForData() {
        return awaitingData.size();
    }

    /** Whether the guest has a square (from its login or respawn until it leaves). */
    public boolean joined() {
        return joined;
    }

    /** The guest joins at ({@code x}, {@code z}): its square, announced in the official spiral. */
    public List<Step> join(double x, double z) {
        List<Step> out = new ArrayList<>();
        int cx = column(x);
        int cz = column(z);
        managedX = x;
        managedZ = z;
        joined = true;
        int step = 0;
        int dx = 0;
        int dz = 0;
        announce(cx, cz, out);
        for (int length = 1; length <= radius * 2; length++) {
            for (int side = 0; side < 2; side++) {
                int[] d = STEPS[step++ % 4];
                for (int i = 0; i < length; i++) {
                    dx += d[0];
                    dz += d[1];
                    announce(cx + dx, cz + dz, out);
                }
            }
        }
        int[] d = STEPS[step % 4];
        for (int i = 0; i < radius * 2; i++) {
            dx += d[0];
            dz += d[1];
            announce(cx + dx, cz + dz, out);
        }
        return out;
    }

    /**
     * The guest stands at ({@code x}, {@code z}): once it is 8 blocks or more from where its square was
     * laid out and in another chunk, the cells that entered the square are announced and the cells
     * that left it unloaded.
     */
    public List<Step> move(double x, double z) {
        List<Step> out = new ArrayList<>();
        double mx = managedX - x;
        double mz = managedZ - z;
        if (!joined || mx * mx + mz * mz < 64.0) {
            return out;
        }
        int cx = column(x);
        int cz = column(z);
        int ox = column(managedX);
        int oz = column(managedZ);
        int sx = cx - ox;
        int sz = cz - oz;
        if (sx == 0 && sz == 0) {
            return out;
        }
        for (int x1 = cx - radius; x1 <= cx + radius; x1++) {
            for (int z1 = cz - radius; z1 <= cz + radius; z1++) {
                if (!inSquare(x1, z1, ox, oz)) {
                    announce(x1, z1, out);
                }
                if (!inSquare(x1 - sx, z1 - sz, cx, cz)) {
                    unload(x1 - sx, z1 - sz, out);
                }
            }
        }
        managedX = x;
        managedZ = z;
        return out;
    }

    /** The guest leaves its square (a respawn, a dimension change): every chunk of it unloads, along x. */
    public List<Step> leave() {
        List<Step> out = new ArrayList<>();
        if (joined) {
            int cx = column(managedX);
            int cz = column(managedZ);
            for (int x1 = cx - radius; x1 <= cx + radius; x1++) {
                for (int z1 = cz - radius; z1 <= cz + radius; z1++) {
                    unload(x1, z1, out);
                }
            }
        }
        joined = false;
        announced.clear();
        awaitingData.clear();
        return out;
    }

    /**
     * A move of the guest's: the first chunk waiting for its data, which leaves the queue, or none
     * while {@link #MAX_IN_FLIGHT} packets wait in the chunk queue.
     */
    public Long next(Link link) {
        if (awaitingData.isEmpty() || link.waiting() >= MAX_IN_FLIGHT) {
            return null;
        }
        Long key = awaitingData.removeFirst();
        announced.put(index(key), true);
        return key;
    }

    /** Long's hash folds x onto z. Near spawn, whole diagonals then share a bucket. Keep x and mix it into z. */
    private static long index(long key) {
        return key ^ ((key >>> 32) * 0x9E3779B9L & 0xFFFFFFFFL);
    }

    private boolean inSquare(int x1, int z1, int cx, int cz) {
        return Math.abs(x1 - cx) <= radius && Math.abs(z1 - cz) <= radius;
    }

    private void announce(int chunkX, int chunkZ, List<Step> out) {
        long k = key(chunkX, chunkZ);
        if (announced.putIfAbsent(index(k), false) == null) {
            awaitingData.add(k);
            out.add(new Step(k, true));
        }
    }

    private void unload(int chunkX, int chunkZ, List<Step> out) {
        long k = key(chunkX, chunkZ);
        Boolean filled = announced.remove(index(k));
        if (filled != null) {
            if (!filled) {
                awaitingData.remove(k);
            }
            out.add(new Step(k, false));
        }
    }
}
