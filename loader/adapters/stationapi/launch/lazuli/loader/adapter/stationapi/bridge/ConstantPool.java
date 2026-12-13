package lazuli.loader.adapter.stationapi.bridge;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UTFDataFormatException;
import java.util.ArrayList;
import java.util.List;

/**
 * A class file's constant pool: UTF-8 entries as strings, other entries as their raw bytes, so the
 * pool writes back byte for byte except where an entry was changed or appended.
 */
final class ConstantPool {
    static final int UTF8 = 1;
    static final int FIELD = 9;
    static final int METHOD = 10;
    static final int INTERFACE_METHOD = 11;
    static final int NAME_AND_TYPE = 12;

    private final List<Integer> tags = new ArrayList<>();
    /** A String for UTF-8, a byte[] for other entries, null for the gap after a long or double. */
    private final List<Object> values = new ArrayList<>();
    private final String entry;

    private ConstantPool(String entry) {
        this.entry = entry;
        tags.add(0);
        values.add(null);
    }

    static ConstantPool read(DataInputStream in, String entry) throws IOException {
        ConstantPool pool = new ConstantPool(entry);
        int count = in.readUnsignedShort();
        for (int index = 1; index < count; index++) {
            int tag = in.readUnsignedByte();
            pool.tags.add(tag);
            if (tag == UTF8) {
                pool.values.add(in.readUTF());
                continue;
            }
            byte[] body = new byte[size(tag, entry)];
            in.readFully(body);
            pool.values.add(body);
            if (tag == 5 || tag == 6) { // long and double take two slots
                pool.tags.add(0);
                pool.values.add(null);
                index++;
            }
        }
        return pool;
    }

    void write(DataOutputStream out) throws IOException {
        if (tags.size() > 0xFFFF) {
            throw new BridgeException(entry + ": the remapped constant pool exceeds 65535 entries");
        }
        out.writeShort(tags.size());
        for (int index = 1; index < tags.size(); index++) {
            int tag = tags.get(index);
            if (tag == 0) {
                continue;
            }
            out.writeByte(tag);
            if (tag != UTF8) {
                out.write((byte[]) values.get(index));
                continue;
            }
            try {
                out.writeUTF((String) values.get(index));
            } catch (UTFDataFormatException error) {
                throw new BridgeException(entry + ": a remapped constant exceeds 65535 bytes");
            }
        }
    }

    private static int size(int tag, String entry) {
        switch (tag) {
            case 7: case 8: case 16: case 19: case 20:
                return 2;
            case 15:
                return 3;
            case 3: case 4: case 9: case 10: case 11: case 12: case 17: case 18:
                return 4;
            case 5: case 6:
                return 8;
            default:
                throw new BridgeException(entry + " has an unknown constant pool tag " + tag);
        }
    }

    int count() {
        return tags.size();
    }

    int tag(int index) {
        return tags.get(index);
    }

    String utf8(int index) {
        return (String) values.get(index);
    }

    void setUtf8(int index, String text) {
        values.set(index, text);
    }

    /** The first or second u2 of a fixed-size entry (a class's name, a reference's class or name-and-type). */
    int ref(int index, int slot) {
        byte[] body = (byte[]) values.get(index);
        return (body[2 * slot] & 0xff) << 8 | body[2 * slot + 1] & 0xff;
    }

    void setRef(int index, int slot, int value) {
        byte[] body = ((byte[]) values.get(index)).clone();
        body[2 * slot] = (byte) (value >> 8);
        body[2 * slot + 1] = (byte) value;
        values.set(index, body);
    }

    /** The internal name a CONSTANT_Class entry names. */
    String className(int index) {
        return utf8(ref(index, 0));
    }

    int addUtf8(String text) {
        tags.add(UTF8);
        values.add(text);
        return tags.size() - 1;
    }

    int addNameAndType(int name, int desc) {
        tags.add(NAME_AND_TYPE);
        values.add(new byte[] {(byte) (name >> 8), (byte) name, (byte) (desc >> 8), (byte) desc});
        return tags.size() - 1;
    }
}
