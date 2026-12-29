package lazuria.multiplayer.modcode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import lazuria.api.Diagnostics;
import lazuria.api.Severity;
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

    /** StationAPI's packets that carry a stack with save data of its own, from a client and to one. */
    private static final List<String> STACKS = Arrays.asList(
            "net/modificationstation/stationapi/impl/network/packet/c2s/play/StationClickSlotC2SPacket",
            "net/modificationstation/stationapi/impl/network/packet/c2s/play/StationPlayerInteractBlockC2SPacket",
            "net/modificationstation/stationapi/impl/network/packet/s2c/play/StationInventoryS2CPacket",
            "net/modificationstation/stationapi/impl/network/packet/s2c/play/StationItemEntitySpawnS2CPacket",
            "net/modificationstation/stationapi/impl/network/packet/s2c/play/StationScreenHandlerSlotUpdateS2CPacket");

    private MessageBounds() {
    }

    static void register(AdapterContext context, String read) {
        context.transforms().register("stack-bounds", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD, STACKS,
                (type, bytes) -> bounded(type, bytes, read, context.diagnostics()));
    }

    /** Save data with its head (a kind and a name), as {@link #saved} reads what is in it. */
    public static DataInput headed(DataInput in) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            DataOutputStream out = new DataOutputStream(bytes);
            int kind = in.readByte();
            out.writeByte(kind);
            if (kind != 0) {
                out.writeUTF(in.readUTF());
                tag(kind, in, out, bytes, 0);
            }
        } catch (IOException error) {
            throw new IllegalStateException("save data: " + error, error);
        }
        return new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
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

    private static void compound(DataInput in, DataOutputStream out, ByteArrayOutputStream so, int depth)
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

    private static void tag(int kind, DataInput in, DataOutputStream out, ByteArrayOutputStream so, int depth)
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

    private static void copy(DataInput in, DataOutputStream out, int length) throws IOException {
        byte[] bytes = new byte[length];
        in.readFully(bytes);
        out.write(bytes);
    }

    /**
     * The message class with the lengths its {@code read} takes looked at. One of another shape, a later version's, stays
     * as it is and the log says that it is not looked at: its messages work, and an owner knows what is open.
     */
    static byte[] bounded(String type, byte[] bytes, String read, Diagnostics log) {
        int[] found = new int[1];
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                MethodVisitor mv = super.visitMethod(access, name, desc, signature, exceptions);
                return name.equals(read) && desc.equals(READS) ? new Reading(mv, type.equals(ModMessages.GLASS_PACKET), found)
                        : mv;
            }
        }, 0);
        if (found[0] == 0) {
            log.log(Severity.WARNING, "net.message-bounds: " + type.replace('/', '.') + " is not read as known; what its "
                    + "messages say they hold is not looked at");
            return null;
        }
        return writer.toByteArray();
    }

    /** The method that reads a message: save data goes through {@link #saved}, an array's length through {@link #length}. */
    private static final class Reading extends MethodVisitor {
        private final boolean saves;
        private final int[] found;

        Reading(MethodVisitor next, boolean saves, int[] found) {
            super(Opcodes.ASM9, next);
            this.saves = saves;
            this.found = found;
        }

        @Override
        public void visitCode() {
            super.visitCode();
            if (saves) {
                found[0]++;
                super.visitVarInsn(Opcodes.ALOAD, 1);
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "saved",
                        "(Ljava/io/DataInputStream;)Ljava/io/DataInputStream;", false);
                super.visitVarInsn(Opcodes.ASTORE, 1);
            }
        }

        @Override
        public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
            if (opcode == Opcodes.INVOKESTATIC && desc.startsWith("(Ljava/io/DataInput;)")) {
                found[0]++;
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "headed", "(Ljava/io/DataInput;)Ljava/io/DataInput;", false);
            }
            super.visitMethodInsn(opcode, owner, name, desc, isInterface);
        }

        @Override
        public void visitIntInsn(int opcode, int operand) {
            if (opcode == Opcodes.NEWARRAY) {
                found[0]++;
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "length", "(I)I", false);
            }
            super.visitIntInsn(opcode, operand);
        }

        @Override
        public void visitTypeInsn(int opcode, String type) {
            if (opcode == Opcodes.ANEWARRAY) {
                found[0]++;
                super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "length", "(I)I", false);
            }
            super.visitTypeInsn(opcode, type);
        }
    }
}
