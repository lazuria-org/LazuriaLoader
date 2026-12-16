package lazuli.loader.tool.worldkit;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * Read-only block access to a saved Beta world (McRegion files in {@code region/}), outside the game:
 * block ids (with the wide-id {@code UpperBlocks} byte when the save has one), metadata, and the block
 * entities, parsed from NBT into maps, lists, boxed numbers, int and long arrays and byte buffers (which compare
 * by content). A chunk StationAPI saved flattened reads the same ({@link Flattened}). A chunk that is not saved
 * reads as air with no block entities.
 */
public final class Region {
    private final Path dir;
    private final Map<Long, Chunk> chunks = new HashMap<>();

    public Region(Path world) {
        this.dir = world.resolve("region");
    }

    /** The number of an item a flattened save names by its name ({@code minecraft:coal}, {@link Flattened#item}). */
    public int item(String name) {
        return Flattened.item(name);
    }

    private static final class Chunk {
        byte[] blocks;
        byte[] upper;
        byte[] data;
        final Map<Long, Object> tiles = new HashMap<>();
        List<Object> entities = new java.util.ArrayList<>();
    }

    public int block(int x, int y, int z) {
        Chunk c = chunk(x, z);
        if (c.blocks == null || y < 0 || y > 127) {
            return 0;
        }
        int i = index(x, y, z);
        return (c.blocks[i] & 255) | (c.upper == null ? 0 : (c.upper[i] & 255) << 8);
    }

    public int meta(int x, int y, int z) {
        Chunk c = chunk(x, z);
        if (c.data == null || y < 0 || y > 127) {
            return 0;
        }
        int i = index(x, y, z);
        return (c.data[i >> 1] >> ((i & 1) * 4)) & 15;
    }

    /** The block entity saved at a spot (its NBT compound), or null. */
    public Object tile(int x, int y, int z) {
        return chunk(x, z).tiles.get(key(x, y, z));
    }

    /** The entities saved in the chunk holding a column (their NBT compounds), in saved order. */
    public List<Object> entities(int x, int z) {
        return chunk(x, z).entities;
    }

    private static int index(int x, int y, int z) {
        return (x & 15) << 11 | (z & 15) << 7 | y;
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x3ffffff) << 38 | ((long) z & 0x3ffffff) << 12 | (y & 0xfff);
    }

    private Chunk chunk(int x, int z) {
        long k = (long) (x >> 4) << 32 ^ ((z >> 4) & 0xffffffffL);
        Chunk c = chunks.get(k);
        if (c == null) {
            try {
                c = load(x >> 4, z >> 4);
            } catch (IOException | DataFormatException error) {
                throw new IllegalStateException("cannot read chunk " + (x >> 4) + "," + (z >> 4) + " of " + dir + ": " + error, error);
            }
            chunks.put(k, c);
        }
        return c;
    }

    @SuppressWarnings("unchecked")
    private Chunk load(int cx, int cz) throws IOException, DataFormatException {
        Chunk c = new Chunk();
        Path file = dir.resolve("r." + (cx >> 5) + "." + (cz >> 5) + ".mcr");
        if (!Files.exists(file)) {
            return c;
        }
        byte[] raw;
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            f.seek(4L * ((cx & 31) + (cz & 31) * 32));
            int offset = f.readInt();
            if (offset == 0) {
                return c;
            }
            f.seek((long) (offset >>> 8) * 4096);
            int length = f.readInt();
            f.readByte();
            raw = new byte[length - 1];
            f.readFully(raw);
        }
        Inflater inflater = new Inflater();
        inflater.setInput(raw);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        while (!inflater.finished()) {
            int n = inflater.inflate(buf);
            if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                break;
            }
            out.write(buf, 0, n);
        }
        inflater.end();
        ByteBuffer in = ByteBuffer.wrap(out.toByteArray());
        in.get();
        int nameLength = in.getShort() & 0xffff;
        in.position(in.position() + nameLength);
        Map<String, Object> level = (Map<String, Object>) ((Map<String, Object>) tag(in, 10)).get("Level");
        c.blocks = bytes(level.get("Blocks"));
        c.upper = bytes(level.get("UpperBlocks"));
        c.data = bytes(level.get("Data"));
        if (level.get(Flattened.SECTIONS) instanceof List) {
            c.blocks = new byte[32768];
            c.upper = new byte[32768];
            c.data = new byte[16384];
            Flattened.read((List<Object>) level.get(Flattened.SECTIONS), c.blocks, c.upper, c.data);
        }
        if (level.get("Entities") instanceof List) {
            c.entities = (List<Object>) level.get("Entities");
        }
        Object tiles = level.get("TileEntities");
        if (tiles instanceof List) {
            for (Object t : (List<Object>) tiles) {
                Map<String, Object> m = (Map<String, Object>) t;
                c.tiles.put(key((Integer) m.get("x"), (Integer) m.get("y"), (Integer) m.get("z")), m);
            }
        }
        return c;
    }

    private static byte[] bytes(Object v) {
        if (!(v instanceof ByteBuffer)) {
            return null;
        }
        ByteBuffer b = ((ByteBuffer) v).duplicate();
        byte[] out = new byte[b.remaining()];
        b.get(out);
        return out;
    }

    /** One NBT payload of type {@code type}. */
    static Object tag(ByteBuffer in, int type) {
        switch (type) {
            case 1:
                return in.get();
            case 2:
                return in.getShort();
            case 3:
                return in.getInt();
            case 4:
                return in.getLong();
            case 5:
                return in.getFloat();
            case 6:
                return in.getDouble();
            case 7:
                byte[] arr = new byte[in.getInt()];
                in.get(arr);
                return ByteBuffer.wrap(arr);
            case 8:
                byte[] s = new byte[in.getShort() & 0xffff];
                in.get(s);
                return new String(s, StandardCharsets.UTF_8);
            case 9:
                int inner = in.get();
                int n = in.getInt();
                List<Object> list = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    list.add(tag(in, inner));
                }
                return list;
            case 10:
                Map<String, Object> map = new LinkedHashMap<>();
                for (int t = in.get(); t != 0; t = in.get()) {
                    byte[] name = new byte[in.getShort() & 0xffff];
                    in.get(name);
                    map.put(new String(name, StandardCharsets.UTF_8), tag(in, t));
                }
                return map;
            case 11:
                int[] ints = new int[in.getInt()];
                for (int i = 0; i < ints.length; i++) {
                    ints[i] = in.getInt();
                }
                return ints;
            case 12:
                long[] longs = new long[in.getInt()];
                for (int i = 0; i < longs.length; i++) {
                    longs[i] = in.getLong();
                }
                return longs;
            default:
                throw new IllegalStateException("unknown NBT tag " + type);
        }
    }
}
