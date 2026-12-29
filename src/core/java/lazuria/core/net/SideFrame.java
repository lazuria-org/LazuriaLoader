package lazuria.core.net;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The frame of the loader's side channels (wide ids, the host's sync): on the wire an {@code int}
 * length, then that many bytes of a deflated payload whose first byte is the message kind. A length
 * below zero or above {@link #MAX} is refused, as the stream's own errors are. Formats:
 * {@code src/multiplayer/formats/side-frame.format}.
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

    /**
     * A deflated payload: {@code byte kind}, then the body. The body is written whole into memory and
     * deflated in one pass: written field by field into the deflater, each field was its own deflate
     * call, on the thread that sends chunks (rule {@code side-frame.buffered}).
     */
    public static byte[] deflate(int kind, Body body) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(raw);
        out.writeByte(kind);
        body.write(out);
        out.flush();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(64, raw.size() / 4));
        java.util.zip.Deflater deflater = new java.util.zip.Deflater(java.util.zip.Deflater.BEST_SPEED);
        try (DeflaterOutputStream deflated = new DeflaterOutputStream(bytes, deflater, BUFFER)) {
            raw.writeTo(deflated);
        } finally {
            deflater.end();
        }
        return bytes.toByteArray();
    }

    /**
     * The most a payload may hold once inflated (16 MiB): the largest there is, the id tables, holds two. A frame of 2 MiB
     * inflates to two thousand, and a reader that keeps what it reads filled the memory.
     */
    public static final long INFLATED = 1L << 24;

    /** What was inflated, up to {@link #INFLATED}; more than that ends as a broken stream does. */
    private static final class Bounded extends FilterInputStream {
        private long left = INFLATED;

        Bounded(InputStream in) {
            super(in);
        }

        @Override
        public int read() throws IOException {
            int read = super.read();
            count(read < 0 ? 0 : 1);
            return read;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int read = super.read(bytes, offset, length);
            count(Math.max(0, read));
            return read;
        }

        private void count(int read) throws IOException {
            left -= read;
            if (left < 0) {
                throw new IOException("a payload of more than " + INFLATED + " bytes");
            }
        }
    }

    /** The payload inflated, positioned at its kind byte, read through a buffer (one inflate call per buffer, not per field). */
    public static DataInputStream inflate(byte[] payload) {
        return new DataInputStream(new BufferedInputStream(new Bounded(new InflaterInputStream(
                new ByteArrayInputStream(payload))), BUFFER));
    }

    private static final int BUFFER = 8192;

    /** A length-prefixed byte run (a frame's payload, an NBT blob, a long text): {@code int length}, then the bytes. */
    public static byte[] readBytes(DataInputStream in, String what) throws IOException {
        return readBytes(in, what, MAX);
    }

    /** One of at most {@code most} bytes: what a guest sends is small, and room is made for it before it arrives. */
    public static byte[] readBytes(DataInputStream in, String what, int most) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > most) {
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
