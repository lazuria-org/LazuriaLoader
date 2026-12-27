package lazuli.loader.adapter.wideids;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The bytecode the wide-ids adapter adds, in runtime names. */
final class WideTransforms {
    static final String CHUNK_API = "lazuli/loader/adapter/wideids/WideChunk";
    static final String STORAGE = "lazuli/loader/adapter/wideids/WideStorage";
    static final String WIRE = "lazuli/loader/adapter/wideids/WideWire";
    static final String PACKET = "lazuli/loader/net/WideIdsPacket";

    private WideTransforms() {
    }

    /**
     * Raises every 256-entry table the class allocates in its static initialiser or its methods
     * ({@code sipush 256} right before {@code newarray}/{@code anewarray}) to {@link WideStorage#CAPACITY}.
     * Returns {@code null} when the class allocates none: the game's tables are wide already.
     */
    static byte[] widen(byte[] bytes) {
        ClassNode node = read(bytes);
        int changed = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                AbstractInsnNode next = insn.getNext();
                boolean table = next != null && (next.getOpcode() == Opcodes.NEWARRAY || next.getOpcode() == Opcodes.ANEWARRAY);
                if (insn.getOpcode() == Opcodes.SIPUSH && ((IntInsnNode) insn).operand == 256 && table) {
                    ((IntInsnNode) insn).operand = WideStorage.CAPACITY;
                    changed++;
                }
            }
        }
        return changed == 0 ? null : write(node);
    }

    /**
     * Gives the chunk class the high bytes ({@link WideChunk}): its block getter and setters move
     * to the interface's names, and methods under the game's names call {@link WideStorage}.
     *
     * @param get the getter's runtime name and descriptor ({@code (III)I})
     * @param set the setter with metadata ({@code (IIIII)Z})
     * @param plain the setter without metadata ({@code (IIII)Z})
     * @param fill the load-time cleanup ({@code ()V})
     * @param light the metadata getter's and the light getter's names and descriptors, then the light type class
     *     and its default level field
     * @param table the game's block table field: owner, name, descriptor
     */
    static byte[] chunk(byte[] bytes, String[] get, String[] set, String[] plain, String[] fill, String[] light,
            String[] table) {
        ClassNode node = read(bytes);
        if (node.interfaces.contains(CHUNK_API)) {
            return null;
        }
        node.interfaces.add(CHUNK_API);
        node.fields.add(new FieldNode(Opcodes.ACC_PUBLIC, "lazuli$wide", "[B", null, null));
        rename(node, get, "lazuli$low");
        guardLow(node);
        heightsOutside(node, light);
        rename(node, set, "lazuli$set");
        rename(node, plain, "lazuli$setPlain");
        rename(node, fill, "lazuli$fill");
        MethodVisitor getter = node.visitMethod(Opcodes.ACC_PUBLIC, "lazuli$wide", "()[B", null, null);
        getter.visitVarInsn(Opcodes.ALOAD, 0);
        getter.visitFieldInsn(Opcodes.GETFIELD, node.name, "lazuli$wide", "[B");
        getter.visitInsn(Opcodes.ARETURN);
        getter.visitMaxs(1, 1);
        MethodVisitor setter = node.visitMethod(Opcodes.ACC_PUBLIC, "lazuli$wide", "([B)V", null, null);
        setter.visitVarInsn(Opcodes.ALOAD, 0);
        setter.visitVarInsn(Opcodes.ALOAD, 1);
        setter.visitFieldInsn(Opcodes.PUTFIELD, node.name, "lazuli$wide", "[B");
        setter.visitInsn(Opcodes.RETURN);
        setter.visitMaxs(2, 2);
        MethodVisitor full = node.visitMethod(Opcodes.ACC_PUBLIC, get[0], get[1], null, null);
        airOutsideHeight(full);
        full.visitVarInsn(Opcodes.ALOAD, 0);
        loadInts(full, 3);
        full.visitVarInsn(Opcodes.ALOAD, 0);
        loadInts(full, 3);
        full.visitMethodInsn(Opcodes.INVOKEVIRTUAL, node.name, "lazuli$low", "(III)I", false);
        full.visitFieldInsn(Opcodes.GETSTATIC, table[0], table[1], table[2]);
        full.visitMethodInsn(Opcodes.INVOKESTATIC, STORAGE, "get", "(L" + CHUNK_API + ";IIII[Ljava/lang/Object;)I", false);
        full.visitInsn(Opcodes.IRETURN);
        full.visitMaxs(9, 4);
        forward(node, set, "set", 5);
        forward(node, plain, "setPlain", 4);
        MethodVisitor cleanup = node.visitMethod(Opcodes.ACC_PUBLIC, fill[0], fill[1], null, null);
        cleanup.visitVarInsn(Opcodes.ALOAD, 0);
        cleanup.visitMethodInsn(Opcodes.INVOKESTATIC, STORAGE, "fill", "(L" + CHUNK_API + ";)V", false);
        cleanup.visitInsn(Opcodes.RETURN);
        cleanup.visitMaxs(1, 1);
        return write(node);
    }

    /** A height outside the chunk reads as air, as StationAPI's flattened chunks answer it (mods read y -1). */
    private static void airOutsideHeight(MethodVisitor getter) {
        org.objectweb.asm.Label inside = new org.objectweb.asm.Label();
        org.objectweb.asm.Label outside = new org.objectweb.asm.Label();
        getter.visitVarInsn(Opcodes.ILOAD, 2);
        getter.visitJumpInsn(Opcodes.IFLT, outside);
        getter.visitVarInsn(Opcodes.ILOAD, 2);
        getter.visitIntInsn(Opcodes.SIPUSH, 128);
        getter.visitJumpInsn(Opcodes.IF_ICMPLT, inside);
        getter.visitLabel(outside);
        getter.visitInsn(Opcodes.ICONST_0);
        getter.visitInsn(Opcodes.IRETURN);
        getter.visitLabel(inside);
    }

    /**
     * The game's own getter, renamed, reads a height outside the chunk as air too: a call bound to it
     * rather than to the new getter (StationAPI's block state lookup on a guest's chunk, which BetterWeather
     * asks for the block under the top one, y -1) would otherwise index the block array at -1.
     */
    private static void guardLow(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (method.name.equals("lazuli$low") && method.desc.equals("(III)I")) {
                MethodNode guard = new MethodNode();
                airOutsideHeight(guard);
                method.instructions.insert(guard.instructions);
                method.maxStack = Math.max(method.maxStack, 2);
            }
        }
    }

    /**
     * A height outside the chunk reads metadata 0 in the game's metadata getter and its light type's default
     * level (sky 15, block 0) in its light getter, where StationAPI's flattened chunks answer from no section: a
     * guest's chunks are the game's, and NatosAtlas' map reads both at y -1.
     */
    private static void heightsOutside(ClassNode node, String[] light) {
        for (MethodNode method : node.methods) {
            boolean meta = method.name.equals(light[0]) && method.desc.equals(light[1]);
            if (!meta && !(method.name.equals(light[2]) && method.desc.equals(light[3]))) {
                continue;
            }
            MethodNode guard = new MethodNode();
            org.objectweb.asm.Label inside = new org.objectweb.asm.Label();
            org.objectweb.asm.Label outside = new org.objectweb.asm.Label();
            int y = meta ? 2 : 3;
            guard.visitVarInsn(Opcodes.ILOAD, y);
            guard.visitJumpInsn(Opcodes.IFLT, outside);
            guard.visitVarInsn(Opcodes.ILOAD, y);
            guard.visitIntInsn(Opcodes.SIPUSH, 128);
            guard.visitJumpInsn(Opcodes.IF_ICMPLT, inside);
            guard.visitLabel(outside);
            if (meta) {
                guard.visitInsn(Opcodes.ICONST_0);
            } else {
                guard.visitVarInsn(Opcodes.ALOAD, 1);
                guard.visitFieldInsn(Opcodes.GETFIELD, light[4], light[5], "I");
            }
            guard.visitInsn(Opcodes.IRETURN);
            guard.visitLabel(inside);
            method.instructions.insert(guard.instructions);
            method.maxStack = Math.max(method.maxStack, 2);
        }
    }

    /** A method under the game's name that hands its int arguments to {@code WideStorage.<target>}. */
    private static void forward(ClassNode node, String[] method, String target, int ints) {
        MethodVisitor out = node.visitMethod(Opcodes.ACC_PUBLIC, method[0], method[1], null, null);
        out.visitVarInsn(Opcodes.ALOAD, 0);
        loadInts(out, ints);
        StringBuilder descriptor = new StringBuilder("(L" + CHUNK_API + ";");
        for (int i = 0; i < ints; i++) {
            descriptor.append('I');
        }
        out.visitMethodInsn(Opcodes.INVOKESTATIC, STORAGE, target, descriptor.append(")Z").toString(), false);
        out.visitInsn(Opcodes.IRETURN);
        out.visitMaxs(ints + 1, ints + 1);
    }

    private static void loadInts(MethodVisitor out, int count) {
        for (int i = 1; i <= count; i++) {
            out.visitVarInsn(Opcodes.ILOAD, i);
        }
    }

    private static void rename(ClassNode node, String[] method, String to) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(method[0]) && m.desc.equals(method[1])) {
                m.name = to;
                m.access = m.access & ~(Opcodes.ACC_PRIVATE | Opcodes.ACC_PROTECTED) | Opcodes.ACC_PUBLIC;
                return;
            }
        }
        throw new IllegalStateException(node.name + " has no " + method[0] + method[1]);
    }

    /**
     * The side channel's packet class, a subclass of the game's packet class: {@code payload}
     * read, written and handled by {@link WideWire}, and {@code create(byte[])}.
     *
     * @param packet the runtime packet class; {@code read}, {@code write}, {@code handle},
     *     {@code size} its methods' runtime name and descriptor
     */
    static byte[] packet(String packet, String[] read, String[] write, String[] handle, String[] size) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, PACKET, null, packet, null);
        w.visitField(Opcodes.ACC_PUBLIC, "payload", "[B", null, null).visitEnd();
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, packet, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        MethodVisitor create = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "create", "([B)L" + packet + ";",
                null, null);
        create.visitTypeInsn(Opcodes.NEW, PACKET);
        create.visitInsn(Opcodes.DUP);
        create.visitMethodInsn(Opcodes.INVOKESPECIAL, PACKET, "<init>", "()V", false);
        create.visitInsn(Opcodes.DUP);
        create.visitVarInsn(Opcodes.ALOAD, 0);
        create.visitFieldInsn(Opcodes.PUTFIELD, PACKET, "payload", "[B");
        create.visitInsn(Opcodes.ARETURN);
        create.visitMaxs(0, 0);
        MethodVisitor in = w.visitMethod(Opcodes.ACC_PUBLIC, read[0], read[1], null, null);
        in.visitVarInsn(Opcodes.ALOAD, 0);
        in.visitVarInsn(Opcodes.ALOAD, 1);
        in.visitMethodInsn(Opcodes.INVOKESTATIC, WIRE, "read", "(Ljava/io/DataInputStream;)[B", false);
        in.visitFieldInsn(Opcodes.PUTFIELD, PACKET, "payload", "[B");
        in.visitInsn(Opcodes.RETURN);
        in.visitMaxs(0, 0);
        MethodVisitor out = w.visitMethod(Opcodes.ACC_PUBLIC, write[0], write[1], null, null);
        out.visitVarInsn(Opcodes.ALOAD, 1);
        out.visitVarInsn(Opcodes.ALOAD, 0);
        out.visitFieldInsn(Opcodes.GETFIELD, PACKET, "payload", "[B");
        out.visitMethodInsn(Opcodes.INVOKESTATIC, WIRE, "write", "(Ljava/io/DataOutputStream;[B)V", false);
        out.visitInsn(Opcodes.RETURN);
        out.visitMaxs(0, 0);
        MethodVisitor apply = w.visitMethod(Opcodes.ACC_PUBLIC, handle[0], handle[1], null, null);
        apply.visitVarInsn(Opcodes.ALOAD, 1);
        apply.visitVarInsn(Opcodes.ALOAD, 0);
        apply.visitFieldInsn(Opcodes.GETFIELD, PACKET, "payload", "[B");
        apply.visitMethodInsn(Opcodes.INVOKESTATIC, WIRE, "handle", "(Ljava/lang/Object;[B)V", false);
        apply.visitInsn(Opcodes.RETURN);
        apply.visitMaxs(0, 0);
        MethodVisitor length = w.visitMethod(Opcodes.ACC_PUBLIC, size[0], size[1], null, null);
        length.visitVarInsn(Opcodes.ALOAD, 0);
        length.visitFieldInsn(Opcodes.GETFIELD, PACKET, "payload", "[B");
        length.visitMethodInsn(Opcodes.INVOKESTATIC, WIRE, "size", "([B)I", false);
        length.visitInsn(Opcodes.IRETURN);
        length.visitMaxs(0, 0);
        w.visitEnd();
        return w.toByteArray();
    }

    private static ClassNode read(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        return node;
    }

    private static byte[] write(ClassNode node) {
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
