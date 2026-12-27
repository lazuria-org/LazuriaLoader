package lazuli.loader.adapter.bridge125;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A small stand-in for the player's 1.2.5 client JAR, written as bytecode in the 1.2.5 client's
 * names: the damage source class {@code md} (which Beta lacks), and a {@code pb} (Block) whose static
 * initialiser builds the stone bricks {@code pb.bm} in one straight run and the brown mushroom block
 * {@code pb.bn} through a local. A user class reads all three.
 */
final class StandIn125 {
    static final String USER = "Era125User";

    private StandIn125() {
    }

    static Map<String, byte[]> jar() {
        Map<String, byte[]> out = new TreeMap<>();
        out.put("md.class", damageSource());
        out.put("pb.class", block());
        out.put("terrain.png", new byte[] {1, 2, 3});
        out.put("lang/en_US.lang", "tile.stonebricksmooth.name=Stone Bricks\n".getBytes(StandardCharsets.UTF_8));
        return out;
    }

    /** The user class: {@code stone()}, {@code generic()}, and, when {@code crooked}, {@code mushroom()}. */
    static SortedMap<String, byte[]> user(boolean crooked) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, USER, null, "java/lang/Object", null);
        MethodVisitor stone = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "stone", "()Ljava/lang/Object;",
                null, null);
        stone.visitCode();
        stone.visitFieldInsn(Opcodes.GETSTATIC, "pb", "bm", "Lpb;");
        stone.visitInsn(Opcodes.ARETURN);
        stone.visitMaxs(0, 0);
        stone.visitEnd();
        MethodVisitor generic = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "generic", "()Z", null, null);
        generic.visitCode();
        generic.visitFieldInsn(Opcodes.GETSTATIC, "md", "k", "Lmd;");
        generic.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "md", "c", "()Z", false);
        generic.visitInsn(Opcodes.IRETURN);
        generic.visitMaxs(0, 0);
        generic.visitEnd();
        if (crooked) {
            MethodVisitor mushroom = cw.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "mushroom",
                    "()Ljava/lang/Object;", null, null);
            mushroom.visitCode();
            mushroom.visitFieldInsn(Opcodes.GETSTATIC, "pb", "bn", "Lpb;");
            mushroom.visitInsn(Opcodes.ARETURN);
            mushroom.visitMaxs(0, 0);
            mushroom.visitEnd();
        }
        cw.visitEnd();
        SortedMap<String, byte[]> entries = new TreeMap<>();
        entries.put(USER + ".class", cw.toByteArray());
        return entries;
    }

    /**
     * A mod TileEntity in 1.2.5 names: {@code canUpdate()} answers its field {@code on}, and
     * {@code updateEntity()} ({@code n_}) counts its ticks in {@code ticks}.
     */
    static SortedMap<String, byte[]> quietTile() {
        return quietTile("TileQuiet", false);
    }

    /** A tile entity like {@link #quietTile()} whose {@code updateEntity()} is empty (no stack at all) when idle. */
    static SortedMap<String, byte[]> quietTile(String name, boolean idle) {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, "kw", null);
        cw.visitField(Opcodes.ACC_PUBLIC, "on", "Z", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PUBLIC, "ticks", "I", null, null).visitEnd();
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "kw", "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor can = cw.visitMethod(Opcodes.ACC_PUBLIC, "canUpdate", "()Z", null, null);
        can.visitCode();
        can.visitVarInsn(Opcodes.ALOAD, 0);
        can.visitFieldInsn(Opcodes.GETFIELD, name, "on", "Z");
        can.visitInsn(Opcodes.IRETURN);
        can.visitMaxs(0, 0);
        can.visitEnd();
        MethodVisitor tick = cw.visitMethod(Opcodes.ACC_PUBLIC, "n_", "()V", null, null);
        tick.visitCode();
        if (!idle) {
            tick.visitVarInsn(Opcodes.ALOAD, 0);
            tick.visitInsn(Opcodes.DUP);
            tick.visitFieldInsn(Opcodes.GETFIELD, name, "ticks", "I");
            tick.visitInsn(Opcodes.ICONST_1);
            tick.visitInsn(Opcodes.IADD);
            tick.visitFieldInsn(Opcodes.PUTFIELD, name, "ticks", "I");
        }
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        tick.visitEnd();
        cw.visitEnd();
        SortedMap<String, byte[]> entries = new TreeMap<>();
        entries.put(name + ".class", cw.toByteArray());
        return entries;
    }

    private static byte[] damageSource() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "md", null, "java/lang/Object", null);
        cw.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "k", "Lmd;", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PUBLIC, "n", "Ljava/lang/String;", null, null).visitEnd();
        cw.visitField(Opcodes.ACC_PRIVATE, "q", "Z", null, null).visitEnd();
        MethodVisitor init = cw.visitMethod(Opcodes.ACC_PROTECTED, "<init>", "(Ljava/lang/String;)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitFieldInsn(Opcodes.PUTFIELD, "md", "n", "Ljava/lang/String;");
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitInsn(Opcodes.ICONST_1);
        init.visitFieldInsn(Opcodes.PUTFIELD, "md", "q", "Z");
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor c = cw.visitMethod(Opcodes.ACC_PUBLIC, "c", "()Z", null, null);
        c.visitCode();
        c.visitVarInsn(Opcodes.ALOAD, 0);
        c.visitFieldInsn(Opcodes.GETFIELD, "md", "q", "Z");
        c.visitInsn(Opcodes.IRETURN);
        c.visitMaxs(0, 0);
        c.visitEnd();
        MethodVisitor clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitTypeInsn(Opcodes.NEW, "md");
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitLdcInsn("generic");
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, "md", "<init>", "(Ljava/lang/String;)V", false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, "md", "k", "Lmd;");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }

    /** Only the static initialiser of 1.2.5's Block matters to the bridge: it never loads this class. */
    private static byte[] block() {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "pb", null, "java/lang/Object", null);
        MethodVisitor clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitCode();
        clinit.visitTypeInsn(Opcodes.NEW, "pb");
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitIntInsn(Opcodes.BIPUSH, 98);
        clinit.visitIntInsn(Opcodes.BIPUSH, 54);
        clinit.visitFieldInsn(Opcodes.GETSTATIC, "acn", "e", "Lacn;");
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, "pb", "<init>", "(IILacn;)V", false);
        clinit.visitLdcInsn(1.5F);
        clinit.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "pb", "a", "(F)Lpb;", false);
        clinit.visitLdcInsn("stonebricksmooth");
        clinit.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "pb", "a", "(Ljava/lang/String;)Lpb;", false);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, "pb", "bm", "Lpb;");
        clinit.visitTypeInsn(Opcodes.NEW, "pb");
        clinit.visitInsn(Opcodes.DUP);
        clinit.visitIntInsn(Opcodes.BIPUSH, 99);
        clinit.visitIntInsn(Opcodes.BIPUSH, 126);
        clinit.visitFieldInsn(Opcodes.GETSTATIC, "acn", "e", "Lacn;");
        clinit.visitMethodInsn(Opcodes.INVOKESPECIAL, "pb", "<init>", "(IILacn;)V", false);
        clinit.visitVarInsn(Opcodes.ASTORE, 0);
        clinit.visitVarInsn(Opcodes.ALOAD, 0);
        clinit.visitFieldInsn(Opcodes.PUTSTATIC, "pb", "bn", "Lpb;");
        clinit.visitInsn(Opcodes.RETURN);
        clinit.visitMaxs(0, 0);
        clinit.visitEnd();
        cw.visitEnd();
        return cw.toByteArray();
    }
}
