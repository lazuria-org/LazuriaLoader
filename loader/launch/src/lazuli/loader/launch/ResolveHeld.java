package lazuli.loader.launch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * What one saved world holds, read from its files without the game (loader/docs/RESOLVER.md, "The same mod"):
 * the names a StationAPI world saves ({@code coralreef:coral_brown}, {@code modloader:item_4032}), the string ids
 * of its entities, block entities and spawners ({@code Bunny}, {@code Macerator}), and, in a world StationAPI did not
 * save, the block numbers of its chunks and the item numbers of its stacks.
 */
final class ResolveHeld {
    /** The game's own entity and block entity ids: no mod's evidence. */
    private static final Set<String> GAME = new TreeSet<>(java.util.Arrays.asList("Arrow", "Snowball", "Item",
            "Painting", "Mob", "Monster", "Creeper", "Skeleton", "Spider", "Giant", "Zombie", "Slime", "Ghast",
            "PigZombie", "Pig", "Sheep", "Cow", "Chicken", "Squid", "Wolf", "PrimedTnt", "FallingSand", "Minecart",
            "Boat", "Furnace", "Chest", "Trap", "Sign", "MobSpawner", "Music", "Piston", "RecordPlayer"));
    private static final byte[] ID = {8, 0, 2, 'i', 'd'};
    private static final byte[] ENTITY_ID = {8, 0, 8, 'E', 'n', 't', 'i', 't', 'y', 'I', 'd'};
    private static final byte[] NUMBER = {2, 0, 2, 'i', 'd'};
    private static final byte[] BLOCKS = {7, 0, 6, 'B', 'l', 'o', 'c', 'k', 's'};
    /** MangoPack's high byte of each block, beside the game's {@code Blocks}. */
    private static final byte[] UPPER = {7, 0, 11, 'U', 'p', 'p', 'e', 'r', 'B', 'l', 'o', 'c', 'k', 's'};
    private static final byte[] X = {3, 0, 4, 'x', 'P', 'o', 's'};
    private static final byte[] Z = {3, 0, 4, 'z', 'P', 'o', 's'};

    final boolean station;
    final Set<String> names = new TreeSet<>();
    final Set<String> ids = new TreeSet<>();
    final BitSet blocks = new BitSet();
    final BitSet items = new BitSet();

    private ResolveHeld(boolean station) {
        this.station = station;
    }

    /** The worlds read by this plan: the same-mod choices ask a world once per choice. */
    private static final java.util.Map<Path, ResolveHeld> READ = new java.util.HashMap<>();

    /** A new plan reads the worlds again. */
    static void forget() {
        READ.clear();
    }

    static ResolveHeld read(Path world) throws IOException {
        ResolveHeld known = READ.get(world.toAbsolutePath().normalize());
        if (known != null) {
            return known;
        }
        ResolveHeld out = new ResolveHeld(new String(bytes(world.resolve("level.dat")), StandardCharsets.ISO_8859_1)
                .contains("stationapi:"));
        List<Path> files;
        try (Stream<Path> walk = Files.walk(world)) {
            files = walk.filter(Files::isRegularFile).sorted().collect(java.util.stream.Collectors.toList());
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            if (name.endsWith(".mcr") || name.endsWith(".mca")) {
                for (byte[] chunk : chunks(Files.readAllBytes(file))) {
                    out.scan(chunk);
                    out.blocks(chunk, file.getParent().resolve("lazuli-wide"));
                }
            } else if (name.endsWith(".dat") && !file.getParent().endsWith("lazuli-wide")) {
                out.scan(bytes(file));
            }
        }
        out.ids.removeAll(GAME);
        out.ids.removeIf(id -> id.length() < 3); // a letter or two is any class's constant
        READ.put(world.toAbsolutePath().normalize(), out);
        return out;
    }

    private void scan(byte[] nbt) {
        for (int i = 0; i < nbt.length; i++) {
            if (nbt[i] == ':') {
                String name = name(nbt, i);
                if (name != null) {
                    names.add(name);
                }
            } else if (nbt[i] == 8 && (at(nbt, i, ID) || at(nbt, i, ENTITY_ID))) {
                int start = i + (nbt[i + 2] == 2 ? ID.length : ENTITY_ID.length);
                int length = start + 2 <= nbt.length ? ((nbt[start] & 255) << 8) | (nbt[start + 1] & 255) : -1;
                if (length > 0 && start + 2 + length <= nbt.length) {
                    ids.add(new String(nbt, start + 2, length, StandardCharsets.UTF_8));
                }
            } else if (!station && nbt[i] == 2 && at(nbt, i, NUMBER) && i + 6 < nbt.length) {
                items.set(((nbt[i + 5] & 255) << 8) | (nbt[i + 6] & 255));
            }
        }
    }

    /**
     * The block numbers of a chunk StationAPI did not save: the game's low byte, with the high byte MangoPack keeps
     * beside it ({@code UpperBlocks}) or the loader's wide-ids sidecar keeps next to the region file.
     */
    private void blocks(byte[] nbt, Path wide) throws IOException {
        if (station) {
            return;
        }
        byte[] low = array(nbt, BLOCKS);
        byte[] high = array(nbt, UPPER);
        Path sidecar = wide.resolve("c." + number(nbt, X) + "." + number(nbt, Z) + ".dat");
        if (high == null && Files.isRegularFile(sidecar)) {
            high = bytes(sidecar);
        }
        for (int b = 0; low != null && b < low.length; b++) {
            blocks.set((low[b] & 255) | (high != null && b < high.length ? (high[b] & 255) << 8 : 0));
        }
    }

    private static byte[] array(byte[] nbt, byte[] tag) {
        for (int i = 0; i + tag.length + 4 <= nbt.length; i++) {
            if (nbt[i] == tag[0] && at(nbt, i, tag)) {
                int at = i + tag.length;
                int length = number(nbt, at);
                return length >= 0 && at + 4 + length <= nbt.length
                        ? java.util.Arrays.copyOfRange(nbt, at + 4, at + 4 + length) : null;
            }
        }
        return null;
    }

    private static int number(byte[] nbt, byte[] tag) {
        for (int i = 0; i + tag.length + 4 <= nbt.length; i++) {
            if (nbt[i] == tag[0] && at(nbt, i, tag)) {
                return number(nbt, i + tag.length);
            }
        }
        return 0;
    }

    private static int number(byte[] nbt, int at) {
        return ((nbt[at] & 255) << 24) | ((nbt[at + 1] & 255) << 16) | ((nbt[at + 2] & 255) << 8) | (nbt[at + 3] & 255);
    }

    private static boolean at(byte[] nbt, int i, byte[] tag) {
        if (i + tag.length > nbt.length) {
            return false;
        }
        for (int k = 0; k < tag.length; k++) {
            if (nbt[i + k] != tag[k]) {
                return false;
            }
        }
        return true;
    }

    /** The NBT string around a colon, when its two length bytes precede it: {@code namespace:path}. */
    private static String name(byte[] nbt, int colon) {
        int start = colon;
        while (start > 0 && identifier(nbt[start - 1])) {
            start--;
        }
        // a low length byte can look like a name's character
        for (int s = start; s <= start + 1 && s < colon; s++) {
            int n = s >= 2 && nbt[s - 2] == 0 ? nbt[s - 1] & 255 : -1; // names are shorter than 256
            if (n > colon - s && s + n <= nbt.length) {
                return new String(nbt, s, n, StandardCharsets.ISO_8859_1);
            }
        }
        return null;
    }

    private static boolean identifier(byte b) {
        return (b >= 'a' && b <= 'z') || (b >= '0' && b <= '9') || b == '_' || b == '-' || b == '.';
    }

    /** The string constants of an archive's classes that are among the wanted ones. */
    static Set<String> constants(Path archive, Set<String> wanted) throws IOException {
        Set<String> out = new TreeSet<>();
        if (wanted.isEmpty()) {
            return out;
        }
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(archive.toFile())) {
            for (java.util.zip.ZipEntry entry : java.util.Collections.list(zip.entries())) {
                if (entry.getName().endsWith(".class")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        utf8(new java.io.DataInputStream(in), wanted, out);
                    } catch (java.io.EOFException cut) {
                        // no class file: nothing it spells runs
                    }
                }
            }
        } catch (java.util.zip.ZipException unreadable) {
            // the adapters report an archive they cannot read
        }
        return out;
    }

    private static void utf8(java.io.DataInputStream in, Set<String> wanted, Set<String> out) throws IOException {
        if (in.readInt() != 0xCAFEBABE) {
            return;
        }
        in.readInt();
        int count = in.readUnsignedShort();
        for (int i = 1; i < count; i++) {
            int tag = in.readUnsignedByte();
            if (tag == 1) {
                String text = in.readUTF();
                if (wanted.contains(text)) {
                    out.add(text);
                }
            } else if (tag == 5 || tag == 6) {
                in.readLong();
                i++;
            } else {
                in.skipBytes(tag == 7 || tag == 8 || tag == 16 || tag == 19 || tag == 20 ? 2 : tag == 15 ? 3 : 4);
            }
        }
    }

    /** Each chunk of a region file, inflated. */
    private static List<byte[]> chunks(byte[] region) throws IOException {
        List<byte[]> out = new ArrayList<>();
        for (int i = 0; i + 4 <= Math.min(4096, region.length); i += 4) {
            int offset = (((region[i] & 255) << 16) | ((region[i + 1] & 255) << 8) | (region[i + 2] & 255)) * 4096;
            if (offset == 0 || offset + 5 > region.length) {
                continue;
            }
            int length = ((region[offset] & 255) << 24) | ((region[offset + 1] & 255) << 16)
                    | ((region[offset + 2] & 255) << 8) | (region[offset + 3] & 255);
            if (length < 1 || offset + 4 + length > region.length) {
                continue;
            }
            try {
                out.add(region[offset + 4] == 1
                        ? all(new GZIPInputStream(new java.io.ByteArrayInputStream(region, offset + 5, length - 1)))
                        : zlib(region, offset + 5, length - 1));
            } catch (IOException | java.util.zip.DataFormatException damaged) {
                // a chunk the game could not read either
            }
        }
        return out;
    }

    private static byte[] zlib(byte[] bytes, int offset, int length) throws java.util.zip.DataFormatException {
        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
        inflater.setInput(bytes, offset, length);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        while (!inflater.finished() && !inflater.needsInput()) {
            out.write(buffer, 0, inflater.inflate(buffer));
        }
        inflater.end();
        return out.toByteArray();
    }

    private static byte[] bytes(Path file) throws IOException {
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            return all(in);
        } catch (java.util.zip.ZipException notGzip) {
            return Files.readAllBytes(file);
        }
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[65536];
        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }
}
