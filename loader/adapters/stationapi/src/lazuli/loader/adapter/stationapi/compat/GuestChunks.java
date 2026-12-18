package lazuli.loader.adapter.stationapi.compat;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Collection;

/**
 * Writes a chunk packet into StationAPI's chunk (loader/docs/RESOLVER.md, "Guest worlds"): its blocks with the full
 * ids that came ahead of it, then metadata, block light and sky light, with no block callback, as StationAPI's own
 * chunk packet fills it. StationAPI is read through reflection: the loader does not link against it.
 */
public final class GuestChunks {
    private static final String FLATTENED = GuestWorlds.FLATTENED.replace('/', '.');
    private static final String SECTION = "net.modificationstation.stationapi.impl.world.chunk.ChunkSection";
    private static final String HEIGHTS = "m_71750474";
    private static final String CHUNK_AT = "m_27928573";
    private static final String GET = "m_55540380";
    private static Methods methods;

    private GuestChunks() {
    }

    /** StationAPI's members, found once from its own classes. */
    static final class Methods {
        final Method section;
        final Method heights;
        final Method state;
        final Method set;
        final Method chunkState;
        final Method chunkSet;
        final Method bottom;
        final Method metadata;
        final Method defaultState;
        final Method id;
        final java.lang.reflect.Field x;
        final java.lang.reflect.Field z;
        final java.lang.reflect.Field table;
        final java.lang.reflect.Field sections;
        final java.lang.reflect.Field blockLight;
        final java.lang.reflect.Field skyLight;
        final java.lang.reflect.Field data;

        Methods(Class<?> chunk) throws ReflectiveOperationException {
            ClassLoader loader = chunk.getClassLoader();
            Class<?> type = Class.forName(SECTION, true, loader);
            section = chunk.getMethod("getOrCreateSection", int.class, boolean.class);
            heights = chunk.getMethod(HEIGHTS);
            state = type.getMethod("getBlockState", int.class, int.class, int.class);
            set = type.getMethod("setBlockState", int.class, int.class, int.class, state.getReturnType());
            chunkState = chunk.getMethod("getBlockState", int.class, int.class, int.class);
            chunkSet = chunk.getMethod("setBlockState", int.class, int.class, int.class, state.getReturnType());
            bottom = type.getMethod("getYOffset");
            metadata = type.getMethod("getMetadataArray");
            defaultState = Class.forName("net.modificationstation.stationapi.api.block.StationFlatteningBlock", true, loader)
                    .getMethod("getDefaultState");
            id = chunk.getMethod(GET, int.class, int.class, int.class);
            x = chunk.getField("f_61945954");
            z = chunk.getField("f_46577147");
            table = Class.forName("net.minecraft.unmapped.C_81592558", true, loader).getField("f_44428008");
            sections = chunk.getField("sections");
            blockLight = type.getDeclaredField("blockLightArray");
            skyLight = type.getDeclaredField("skyLightArray");
            blockLight.setAccessible(true);
            skyLight.setAccessible(true);
            data = metadata.getReturnType().getField("data");
        }
    }

    static boolean flattened(Object chunk) {
        for (Class<?> type = chunk == null ? null : chunk.getClass(); type != null; type = type.getSuperclass()) {
            if (type.getName().equals(FLATTENED)) {
                return true;
            }
        }
        return false;
    }

    static synchronized Methods methods(Object chunk) throws ReflectiveOperationException {
        if (methods == null) {
            Class<?> type = chunk.getClass();
            while (!type.getName().equals(FLATTENED)) {
                type = type.getSuperclass();
            }
            methods = new Methods(type);
        }
        return methods;
    }

    /** The world coordinates of the chunk's corner. */
    static int[] corner(Object chunk) {
        try {
            Methods of = methods(chunk);
            return new int[] {of.x.getInt(chunk) * 16, of.z.getInt(chunk) * 16};
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The block of a number, or null: StationAPI may replace the table as it grows. */
    static Object block(Object chunk, int id) {
        try {
            Object[] blocks = (Object[]) methods(chunk).table.get(null);
            return id >= 0 && id < blocks.length ? blocks[id] : null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The world's chunk at a chunk place. */
    static Object at(Object world, int x, int z) {
        try {
            return world.getClass().getMethod(CHUNK_AT, int.class, int.class).invoke(world, x, z);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("the chunk at " + x + " " + z + ": " + error, error);
        }
    }

    /** The place after the bytes read, or -1 for a chunk that is not StationAPI's: the game's code reads them. */
    public static int unpack(Object chunk, byte[] in, int x0, int y0, int z0, int x1, int y1, int z1, int offset) {
        if (!flattened(chunk)) {
            return -1;
        }
        try {
            return new Unpacking(chunk, new int[] {x0, y0, z0, x1, y1, z1}).read(in, offset);
        } catch (InvocationTargetException error) {
            throw new IllegalStateException("a chunk packet into StationAPI's chunk: " + error.getCause(), error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("a chunk packet into StationAPI's chunk: " + error, error);
        }
    }

    /** One packet's box in one chunk: positions in the chunk, ends exclusive. */
    private static final class Unpacking {
        private final Methods of;
        private final Object chunk;
        private final int[] box;
        private final Object[] sections = new Object[8];

        Unpacking(Object chunk, int[] box) throws ReflectiveOperationException {
            this.of = methods(chunk);
            this.chunk = chunk;
            this.box = box;
            for (int y = box[1] & ~15; y < box[4]; y += 16) {
                sections[y >> 4] = of.section.invoke(chunk, y, true);
            }
        }

        int read(byte[] in, int offset) throws ReflectiveOperationException {
            int at = blocks(in, offset);
            of.heights.invoke(chunk);
            byte[][] metadata = new byte[8][];
            byte[][] block = new byte[8][];
            byte[][] sky = new byte[8][];
            for (int i = 0; i < 8; i++) {
                if (sections[i] != null) {
                    metadata[i] = (byte[]) of.data.get(of.metadata.invoke(sections[i]));
                    block[i] = (byte[]) of.data.get(of.blockLight.get(sections[i]));
                    sky[i] = (byte[]) of.data.get(of.skyLight.get(sections[i]));
                }
            }
            return nibbles(in, nibbles(in, nibbles(in, at, metadata), block), sky);
        }

        private int blocks(byte[] in, int offset) throws ReflectiveOperationException {
            int[] wide = wide();
            int at = offset;
            for (int x = box[0]; x < box[3]; x++) {
                for (int z = box[2]; z < box[5]; z++) {
                    for (int y = box[1]; y < box[4]; y++) {
                        int low = in[at++] & 255;
                        int full = wide == null ? 0 : wide[x << 11 | z << 7 | y];
                        Object block = block(chunk, full != 0 && (full & 255) == low ? full : low);
                        Object state = of.defaultState.invoke(block == null ? block(chunk, 0) : block);
                        if (of.state.invoke(sections[y >> 4], x, y & 15, z) != state) {
                            of.set.invoke(sections[y >> 4], x, y & 15, z, state);
                        }
                    }
                }
            }
            return at;
        }

        /** The full ids waiting for this packet, by place in the chunk; null for none. */
        private int[] wide() {
            Collection<?> waiting = (Collection<?>) GuestWorlds.events.fire("wide-ids.waiting").result();
            if (waiting == null || waiting.isEmpty()) {
                return null;
            }
            int[] corner = corner(chunk);
            int[] out = new int[32768];
            for (Object each : waiting) {
                int[] e = (int[]) each;
                int x = e[0] - corner[0];
                int z = e[2] - corner[1];
                if ((x & ~15) == 0 && (z & ~15) == 0 && (e[1] & ~127) == 0) {
                    out[x << 11 | z << 7 | e[1]] = e[3];
                }
            }
            return out;
        }

        /** Half a byte per place, the lower place in the low half, into StationAPI's {@code x << 8 | y << 4 | z}. */
        private int nibbles(byte[] in, int offset, byte[][] out) {
            int at = offset;
            for (int x = box[0]; x < box[3]; x++) {
                for (int z = box[2]; z < box[5]; z++) {
                    for (int y = box[1]; y < box[4]; y += 2) {
                        int two = in[at++];
                        put(out[y >> 4], x << 8 | (y & 15) << 4 | z, two & 15);
                        put(out[y + 1 >> 4], x << 8 | (y + 1 & 15) << 4 | z, two >> 4 & 15);
                    }
                }
            }
            return at;
        }

        private static void put(byte[] out, int index, int value) {
            int i = index >> 1;
            out[i] = (byte) ((index & 1) == 0 ? out[i] & 240 | value : out[i] & 15 | value << 4);
        }
    }
}
