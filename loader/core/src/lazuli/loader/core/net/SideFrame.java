package lazuli.loader.core.net;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The frame of the loader's side channels (wide ids, the host's sync): on the wire an {@code int}
 * length, then that many bytes of a deflated payload whose first byte is the message kind. A length
 * below zero or above {@link #MAX} is refused, as the stream's own errors are. Formats:
 * {@code loader/formats/side-frame.format}.
 */
public final class SideFrame {
    /** The largest payload or length-prefixed field a peer accepts (2 MiB). */
    public static final int MAX = 1 << 21;

    /** The fields after a message's kind byte. */
    public interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    private SideFrame() {
    }

    /** A deflated payload: {@code byte kind}, then the body. */
    public static byte[] deflate(int kind, Body body) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            out.writeByte(kind);
            body.write(out);
        }
        return bytes.toByteArray();
    }

    /** The payload inflated, positioned at its kind byte. */
    public static DataInputStream inflate(byte[] payload) {
        return new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(payload)));
    }

    /** A length-prefixed byte run (a frame's payload, an NBT blob, a long text): {@code int length}, then the bytes. */
    public static byte[] readBytes(DataInputStream in, String what) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX) {
            throw new IOException(what + " of " + length + " bytes");
        }
        byte[] raw = new byte[length];
        in.readFully(raw);
        return raw;
    }

    public static void writeBytes(DataOutputStream out, byte[] raw) throws IOException {
        out.writeInt(raw.length);
        out.write(raw);
    }
}
