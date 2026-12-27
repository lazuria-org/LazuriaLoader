package lazuli.loader.adapter.host;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * A mirrored block entity field's value on the wire (the host's field mirror, {@code host-fields.format}):
 * its type's own size, a float or double by its bits, a string as a presence flag and {@code writeUTF}.
 */
public final class FieldValues {
    private FieldValues() {
    }

    public static void write(DataOutputStream out, Class<?> t, long v, String text) throws IOException {
        if (t == String.class) {
            out.writeBoolean(text != null);
            if (text != null) {
                out.writeUTF(text);
            }
        } else if (t == boolean.class) {
            out.writeBoolean(v != 0);
        } else if (t == byte.class) {
            out.writeByte((int) v);
        } else if (t == short.class) {
            out.writeShort((int) v);
        } else if (t == char.class) {
            out.writeChar((int) v);
        } else if (t == int.class || t == float.class) {
            out.writeInt((int) v); // a float's bits: the reader takes them back as the float
        } else {
            out.writeLong(v); // a long, or a double's bits
        }
    }

    public static Object read(DataInputStream in, Class<?> t) throws IOException {
        if (t == String.class) {
            return in.readBoolean() ? in.readUTF() : null;
        } else if (t == boolean.class) {
            return in.readBoolean();
        } else if (t == byte.class) {
            return in.readByte();
        } else if (t == short.class) {
            return in.readShort();
        } else if (t == char.class) {
            return in.readChar();
        } else if (t == int.class) {
            return in.readInt();
        } else if (t == long.class) {
            return in.readLong();
        } else if (t == float.class) {
            return Float.intBitsToFloat(in.readInt());
        }
        return Double.longBitsToDouble(in.readLong());
    }
}
