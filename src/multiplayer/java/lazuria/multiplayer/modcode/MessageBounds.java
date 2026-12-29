package lazuria.multiplayer.modcode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * How much a mod message of StationAPI's or Glass Networking's may say it holds (rule {@code net.message-bounds}). Both are
 * read as soon as a connection is open, before a login. StationAPI's makes an array of the length it reads, up to two
 * thousand million, before the first of its values is there; Glass Networking's reads save data, where a list of nothing may
 * be as long and takes no byte. A few bytes from anybody took all the memory of a host.
 */
public final class MessageBounds {
    /** The most values of one array, and the most bytes of one message's save data: a side frame's. */
    static final int MOST = 1 << 21;
    /** The deepest save data in save data. */
    static final int DEEP = 64;
    private static final String SELF = "lazuria/multiplayer/modcode/MessageBounds";
    private static final String READS = "(Ljava/io/DataInputStream;)V";
    /** The bytes a tag of each kind takes; what has a length of its own is read by it. */
    private static final int[] SIZES = {0, 1, 2, 4, 8, 4, 8};

    private MessageBounds() {
    }

    /** A length a message names, as it is when an array may have it. */
    public static int length(int named) {
        if (named < 0 || named > MOST) {
            throw new IllegalStateException("a mod message with an array of " + named);
        }
        return named;
    }

    /** The save data a message holds, read once and found to be of a size, and a stream of it to read it from. */
    public static DataInputStream saved(DataInputStream in) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            compound(in, new DataOutputStream(bytes), bytes, 0);
        } catch (IOException error) {
            throw new IllegalStateException("a mod message: " + error, error);
        }
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
    }

    private static void compound(DataInputStream in, DataOutputStream out, ByteArrayOutputStream so, int depth)
            throws IOException {
        for (int kind = in.readByte(); ; kind = in.readByte()) {
            out.writeByte(kind);
            if (kind == 0) {
                return;
            }
            out.writeUTF(in.readUTF());
            tag(kind, in, out, so, depth);
        }
    }

    private static void tag(int kind, DataInputStream in, DataOutputStream out, ByteArrayOutputStream so, int depth)
            throws IOException {
        if (depth > DEEP || so.size() > MOST) {
            throw new IOException("save data too deep or too long");
        }
        if (kind == 7) {
            copy(in, out, named(in.readInt(), out));
        } else if (kind == 8) {
            out.writeUTF(in.readUTF());
        } else if (kind == 9) {
            int of = in.readByte();
            out.writeByte(of);
            int count = named(in.readInt(), out);
            if (of == 0 && count > 0) {
                throw new IOException("a list of nothing");
            }
            for (int i = 0; i < count; i++) {
                tag(of, in, out, so, depth + 1);
            }
        } else if (kind == 10) {
            compound(in, out, so, depth + 1);
        } else if (kind > 0 && kind < SIZES.length) {
            copy(in, out, SIZES[kind]);
        } else {
            throw new IOException("save data of kind " + kind);
        }
    }

    private static int named(int length, DataOutputStream out) throws IOException {
        if (length < 0 || length > MOST) {
            throw new IOException("save data of " + length);
        }
        out.writeInt(length);
        return length;
    }

    private static void copy(DataInputStream in, DataOutputStream out, int length) throws IOException {
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        out.write(bytes);
    }

    /** The message class with the lengths its {@code read} takes looked at; as it was for a class of another shape. */
    static byte[] bounded(String type, byte[] bytes, String read) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                return name.equals(read) && desc.equals(READS) ? new Reading(mv, type.equals(ModMessages.GLASS_PACKET)) : mv;
            }
        }, 0);
        return writer.toByteArray();
    }

    /** The method that reads a message: save data goes through {@link #saved}, an array's length through {@link #length}. */
    private static final class Reading extends MethodVisitor {
        private final boolean saves;

        Reading(MethodVisitor next, boolean saves) {
            super(Opcodes.ASM9, next);
            this.saves = saves;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            if (saves) {
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "saved",
                        "(Ljava/io/DataInputStream;)Ljava/io/DataInputStream;", false);
                super.visitVarInsn(Opcodes.ASTORE, 1);
            }
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            if (opcode == Opcodes.NEWARRAY) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "length", "(I)I", false);
            }
            super.visitIntInsn(opcode, operand);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (opcode == Opcodes.ANEWARRAY) {
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "length", "(I)I", false);
            }
            super.visitTypeInsn(opcode, type);
        }
    }
}
