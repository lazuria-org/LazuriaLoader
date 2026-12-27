package lazuria.mods.wideids;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import lazuria.hooks.b173.Access;
import lazuria.api.LoaderException;

/**
 * Block ids up to {@link #CAPACITY} in a game that keeps one byte per block: the chunk keeps the
 * low byte where the game keeps it, and {@link WideChunk#lazuria$wide} the high byte. Saves keep the
 * high bytes in a sidecar next to the region files ({@code lazuria-wide/c.<x>.<z>.dat}), so the
 * region files stay readable by the original game. When the game already holds wide ids itself
 * (its block table was never 256 long), {@link #own} is false and every call goes straight to
 * the game.
 */
public final class WideStorage {
    /** The block ids the widened tables hold: the size of the game's item table. */
    public static final int CAPACITY = 32000;
    static final int VOLUME = 16 * 128 * 16;

    /** Whether the loader keeps the high bytes (set when it widened the game's block table). */
    static volatile boolean own;
    private static final Map<Object, Map<Long, byte[]>> PENDING = new WeakHashMap<>();

    private WideStorage() {
    }

    static int index(int x, int y, int z) {
        return x << 11 | z << 7 | y;
    }

    /**
     * The full id at a chunk position, from the low byte the game returned. An id with no block is
     * never shown, as a world load's cleanup leaves a saved chunk: a high byte whose full id has none
     * is stale (the cell changed through a path that left it) and the cell reads as its low byte; a
     * low byte with no block of its own (a wide id's low byte whose high byte has not arrived, or a
     * stale one) reads as air. The game's renderers and block code index the block table with what
     * this returns and fail on an empty slot. The table is the game's own, read where the chunk calls
     * this: mods may replace the table after the game built it, and a copy kept here would show ids
     * the game's table no longer has.
     */
    public static int get(WideChunk chunk, int x, int y, int z, int low, Object[] blocks) {
        if (!own) {
            return low;
        }
        byte[] high = chunk.lazuria$wide();
        int h = high == null ? 0 : high[index(x, y, z)] & 0xff;
        int id = h << 8 | low;
        if (h != 0 && id < blocks.length && blocks[id] != null) {
            return id;
        }
        return blocks[low] != null ? low : 0;
    }

    /** Whether a full id has a block in the game's table (the ids {@link #get} shows). */
    static boolean known(Object[] blocks, int id) {
        return id > 0 && id < blocks.length && blocks[id] != null;
    }

    /** The full id at an index of a chunk's bytes, where the game reads them itself (its random tick, its heights). */
    public static int at(byte[] low, int index, Object chunk) {
        byte[] high = chunk instanceof WideChunk ? ((WideChunk) chunk).lazuria$wide() : null;
        return high == null ? low[index] & 255 : (high[index] & 255) << 8 | low[index] & 255;
    }

    public static boolean set(WideChunk chunk, int x, int y, int z, int id, int metadata) {
        int full = fullId(chunk, x, y, z, id);
        return !dropped(chunk, x, y, z, full) && (!own || prepare(chunk, x, y, z, full, metadata))
                && chunk.lazuria$set(x, y, z, full, metadata);
    }

    /** The plain setter writes metadata 0, as the game's own does. */
    public static boolean setPlain(WideChunk chunk, int x, int y, int z, int id) {
        int full = fullId(chunk, x, y, z, id);
        if (dropped(chunk, x, y, z, full)) {
            return false;
        }
        byte[] high = own ? chunk.lazuria$wide() : null;
        boolean wide = high != null && high[index(x, y, z)] != 0;
        if (wide && full == ((high[index(x, y, z)] & 0xff) << 8 | chunk.lazuria$low(x, y, z))) {
            return false; // the block is there: this setter leaves its metadata, and its block entity
        }
        if (own && !prepare(chunk, x, y, z, full, 0)) {
            return false;
        }
        // the wide block is gone by now, and this setter, which looks at no metadata, would find air over air
        return wide && full == 0 ? chunk.lazuria$set(x, y, z, 0, 0) : chunk.lazuria$setPlain(x, y, z, full);
    }

    /**
     * On a guest, a low byte written straight into a chunk takes the full id waiting for it
     * ({@link WideWire#arrived}): the blocks packet's handler writes each block into its chunk without
     * the world's packet setter ({@code net.block-id}), so the low byte's own block ran its callbacks
     * there (a wireless receiver, 31958, built the block entity of 214, an aggregator, at every toggle).
     */
    private static int fullId(WideChunk chunk, int x, int y, int z, int id) {
        if (id <= 0 || id > 255 || !WideWire.waiting() || !multiplayer(chunk)) {
            return id;
        }
        return WideWire.arrived(worldX(chunk, x), y, worldZ(chunk, z), id);
    }

    /**
     * Whether a guest drops this change: an id with no block here, which the game's setter would
     * call into and crash on (a block packet's low byte whose full id never waited, see
     * {@link WideWire#arrived}). Elsewhere the game keeps its own behaviour.
     */
    private static boolean dropped(WideChunk chunk, int x, int y, int z, int id) {
        if (id == 0 || known((Object[]) Access.block_table(null), id) || !multiplayer(chunk)) {
            return false;
        }
        WideWire.unknown(worldX(chunk, x), y, worldZ(chunk, z), id);
        return true;
    }

    private static int worldX(WideChunk chunk, int x) {
        return (Integer) Access.chunk_x(chunk) * 16 + x;
    }

    private static int worldZ(WideChunk chunk, int z) {
        return (Integer) Access.chunk_z(chunk) * 16 + z;
    }

    private static boolean multiplayer(WideChunk chunk) {
        return Boolean.TRUE.equals(Access.world_multiplayer(Access.chunk_world(chunk)));
    }

    /**
     * Makes the game's own setter see what it can handle, and returns whether it should run.
     * Between ids below 256 nothing changes. An old id above 255 is removed here first (its
     * removal callback, on a world that is not a multiplayer client, as the game does) and the
     * position cleared, so the game sees air; placing air there then gets a different metadata
     * so the game does not take it for no change. A new id above 255 gets its high byte before
     * the game writes the low byte and calls the new block's callback with the full id.
     */
    static boolean prepare(WideChunk chunk, int x, int y, int z, int id, int metadata) {
        int index = index(x, y, z);
        byte[] high = chunk.lazuria$wide();
        int oldHigh = high == null ? 0 : high[index] & 0xff;
        int newHigh = id >>> 8 & 0xff;
        if (oldHigh == 0 && newHigh == 0) {
            return true;
        }
        if (high == null) {
            high = new byte[VOLUME];
            chunk.lazuria$wide(high);
        }
        Object[] blocks = (Object[]) Access.block_table(null);
        int old = oldHigh << 8 | chunk.lazuria$low(x, y, z);
        if (oldHigh == 0 && blocks[old] == null) {
            ((byte[]) Access.chunk_blocks(chunk))[index] = 0; // a bare low byte from chunk data: nothing is there
            old = 0;
        }
        Object nibbles = Access.chunk_metadata(chunk);
        if (old == id && (Integer) Access.nibble_get(nibbles, x, y, z) == metadata) {
            return false;
        }
        if (oldHigh != 0) {
            Object world = Access.chunk_world(chunk);
            if (!Boolean.TRUE.equals(Access.world_multiplayer(world))) {
                Object block = blocks[old];
                int wx = (Integer) Access.chunk_x(chunk) * 16 + x;
                int wz = (Integer) Access.chunk_z(chunk) * 16 + z;
                if (block != null) {
                    Access.block_removed(block, world, wx, y, wz);
                }
            }
            ((byte[]) Access.chunk_blocks(chunk))[index] = 0;
            high[index] = 0;
            if (id == 0) {
                Access.nibble_set(nibbles, x, y, z, metadata ^ 1);
            }
        }
        high[index] = (byte) newHigh;
        return true;
    }

    /**
     * The chunk's load-time cleanup: the sidecar read for it attaches first, then a position whose
     * full id has a block keeps it (its low byte shows the cleanup a registered block while it
     * runs), and one whose full id has none is cleared, as the cleanup clears a low byte.
     */
    public static void fill(WideChunk chunk) {
        if (!own) {
            chunk.lazuria$fill();
            return;
        }
        loaded(chunk);
        byte[] high = chunk.lazuria$wide();
        if (high == null) {
            chunk.lazuria$fill();
            return;
        }
        byte[] low = (byte[]) Access.chunk_blocks(chunk);
        Object[] blocks = (Object[]) Access.block_table(null);
        byte[] kept = new byte[VOLUME];
        for (int i = 0; i < VOLUME; i++) {
            if (high[i] != 0) {
                kept[i] = low[i];
                boolean known = blocks[(high[i] & 0xff) << 8 | low[i] & 0xff] != null;
                high[i] = known ? high[i] : 0;
                low[i] = known ? (byte) 1 : 0;
            }
        }
        chunk.lazuria$fill();
        for (int i = 0; i < VOLUME; i++) {
            low[i] = high[i] != 0 ? kept[i] : low[i];
        }
    }

    /** Clears the high bytes of a chunk-local box the game is about to fill from chunk data. */
    static void clear(WideChunk chunk, int x0, int y0, int z0, int x1, int y1, int z1) {
        byte[] high = chunk.lazuria$wide();
        if (high == null || !own) {
            return;
        }
        for (int x = Math.max(0, x0); x < Math.min(16, x1); x++) {
            for (int z = Math.max(0, z0); z < Math.min(16, z1); z++) {
                for (int y = Math.max(0, y0); y < Math.min(128, y1); y++) {
                    high[index(x, y, z)] = 0;
                }
            }
        }
    }

    private static File sidecar(Object regionDir, int x, int z) {
        return new File(new File((File) regionDir, "lazuria-wide"), "c." + x + "." + z + ".dat");
    }

    /** Before the game reads a chunk: its sidecar, kept until the chunk loads. */
    static void read(Object regionDir, Object world, int x, int z) {
        File file = sidecar(regionDir, x, z);
        if (!own || !file.isFile()) {
            return;
        }
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file.toPath()))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(VOLUME);
            byte[] buffer = new byte[8192];
            for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                out.write(buffer, 0, n);
            }
            if (out.size() != VOLUME) {
                throw new IOException("expected " + VOLUME + " bytes, found " + out.size());
            }
            synchronized (PENDING) {
                PENDING.computeIfAbsent(world, k -> new HashMap<>()).put(key(x, z), out.toByteArray());
            }
        } catch (IOException error) {
            throw new LoaderException("wide-ids.sidecar", file + ": " + error, error);
        }
    }

    /** When a chunk loads: the high bytes read for it, if any. */
    static void loaded(WideChunk chunk) {
        Object world = Access.chunk_world(chunk);
        byte[] high;
        synchronized (PENDING) {
            Map<Long, byte[]> byChunk = PENDING.get(world);
            high = byChunk == null ? null
                    : byChunk.remove(key((Integer) Access.chunk_x(chunk), (Integer) Access.chunk_z(chunk)));
        }
        if (high != null) {
            chunk.lazuria$wide(high);
        }
    }

    /** When the game saves a chunk: its sidecar, or none while every id is below 256. */
    static void saved(Object regionDir, WideChunk chunk) {
        if (!own) {
            return;
        }
        byte[] high = chunk.lazuria$wide();
        File file = sidecar(regionDir, (Integer) Access.chunk_x(chunk), (Integer) Access.chunk_z(chunk));
        try {
            if (high == null || empty(high)) {
                Files.deleteIfExists(file.toPath());
                return;
            }
            Files.createDirectories(file.getParentFile().toPath());
            File partial = new File(file.getPath() + ".tmp");
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(partial.toPath()))) {
                out.write(high);
            }
            Files.move(partial.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException error) {
            throw new LoaderException("wide-ids.sidecar", file + ": " + error, error);
        }
    }

    private static boolean empty(byte[] high) {
        for (byte b : high) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    private static long key(int x, int z) {
        return (long) x << 32 | z & 0xffffffffL;
    }
}
