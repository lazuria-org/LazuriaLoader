package lazuria.tests.accept;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A saved player ({@code saves/<world>/players/<name>.dat}, gzipped NBT) whose inventory (or place) a host scene
 * lays out before the guest joins, as an operator's editor would: each tag is read and written back with its own
 * type, and only the {@code Inventory} list (or {@code Pos}, {@code Motion} and {@code FallDistance}) is replaced.
 */
final class PlayerFile {
    /** One tag: its NBT type and value (a compound is a map of tags, a list a {@link TagList}). */
    record Tag(byte type, Object value) {
    }

    /** A list tag: the type of its elements and the elements. */
    record TagList(byte type, List<Tag> items) {
    }

    private PlayerFile() {
    }

    /**
     * Replaces the player's inventory with {@code stacks}: each {@code {slot, id, damage, count}}, slot 0 to 35 the
     * hotbar and main inventory, as Beta saves it.
     */
    static void inventory(Path file, List<int[]> stacks) throws IOException {
        List<Tag> items = new ArrayList<>();
        for (int[] s : stacks) {
            Map<String, Tag> stack = new LinkedHashMap<>();
            stack.put("Slot", new Tag((byte) 1, (byte) s[0]));
            stack.put("id", new Tag((byte) 2, (short) s[1]));
            stack.put("Damage", new Tag((byte) 2, (short) s[2]));
            stack.put("Count", new Tag((byte) 1, (byte) s[3]));
            items.add(new Tag((byte) 10, stack));
        }
        edit(file, root -> root.put("Inventory", new Tag((byte) 9, new TagList((byte) 10, items))));
    }

    /** Moves the saved player to stand at {@code x y z}, still. */
    static void place(Path file, double x, double y, double z) throws IOException {
        List<Tag> pos = new ArrayList<>();
        List<Tag> motion = new ArrayList<>();
        for (double v : new double[] {x, y, z}) {
            pos.add(new Tag((byte) 6, v));
            motion.add(new Tag((byte) 6, 0.0));
        }
        edit(file, root -> {
            root.put("Pos", new Tag((byte) 9, new TagList((byte) 6, pos)));
            root.put("Motion", new Tag((byte) 9, new TagList((byte) 6, motion)));
            root.put("FallDistance", new Tag((byte) 5, 0.0F));
        });
    }

    /** Reads the file, changes its root compound, writes it back with each tag's own type. */
    @SuppressWarnings("unchecked")
    private static void edit(Path file, java.util.function.Consumer<Map<String, Tag>> change) throws IOException {
        byte[] raw;
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(Files.readAllBytes(file)))) {
            raw = in.readAllBytes();
        }
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw));
        byte type = in.readByte();
        String rootName = in.readUTF();
        Tag root = new Tag(type, read(type, in));
        change.accept((Map<String, Tag>) root.value());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
            out.writeByte(root.type());
            out.writeUTF(rootName);
            write(root, out);
        }
        Files.write(file, bytes.toByteArray());
    }

    private static Object read(byte type, DataInputStream in) throws IOException {
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: {
                byte[] bytes = new byte[in.readInt()];
                in.readFully(bytes);
                return bytes;
            }
            case 8: return in.readUTF();
            case 9: {
                byte inner = in.readByte();
                int n = in.readInt();
                List<Tag> items = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    items.add(new Tag(inner, read(inner, in)));
                }
                return new TagList(inner, items);
            }
            case 10: {
                Map<String, Tag> compound = new LinkedHashMap<>();
                for (byte t = in.readByte(); t != 0; t = in.readByte()) {
                    String name = in.readUTF();
                    compound.put(name, new Tag(t, read(t, in)));
                }
                return compound;
            }
            default: throw new IOException("NBT tag type " + type);
        }
    }

    @SuppressWarnings("unchecked")
    private static void write(Tag tag, DataOutputStream out) throws IOException {
        Object v = tag.value();
        switch (tag.type()) {
            case 1 -> out.writeByte((Byte) v);
            case 2 -> out.writeShort((Short) v);
            case 3 -> out.writeInt((Integer) v);
            case 4 -> out.writeLong((Long) v);
            case 5 -> out.writeFloat((Float) v);
            case 6 -> out.writeDouble((Double) v);
            case 7 -> {
                out.writeInt(((byte[]) v).length);
                out.write((byte[]) v);
            }
            case 8 -> out.writeUTF((String) v);
            case 9 -> {
                TagList list = (TagList) v;
                out.writeByte(list.type());
                out.writeInt(list.items().size());
                for (Tag item : list.items()) {
                    write(item, out);
                }
            }
            case 10 -> {
                for (Map.Entry<String, Tag> entry : ((Map<String, Tag>) v).entrySet()) {
                    out.writeByte(entry.getValue().type());
                    out.writeUTF(entry.getKey());
                    write(entry.getValue(), out);
                }
                out.writeByte(0);
            }
            default -> throw new IOException("NBT tag type " + tag.type());
        }
    }
}
