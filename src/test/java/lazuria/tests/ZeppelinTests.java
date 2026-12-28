package lazuria.tests;

import lazuria.mods.patches.zeppelin.ZeppelinCargoPatch;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

/** Zeppelin's own faults with other mods' machines, which the loader mends. */
public final class ZeppelinTests {
    private ZeppelinTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static byte[] type(String name, String method, String desc) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, method, desc, null, null);
        m.visitCode();
        m.visitInsn(Opcodes.ICONST_1);
        m.visitInsn(Opcodes.IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    /** The question goes to the loader, which asks a new one of the machine's class; a class without it is left alone. */
    public static void testAShipAsksWhetherAMachineCanBeCopied() throws Exception {
        byte[] tile = type("Zeppelin/CraftTileEntity", "isSupportedTile", "(Ljava/lang/Object;)Z");
        byte[] patched = ZeppelinCargoPatch.supports(tile, "(Ljava/lang/Object;)Z");
        Object says = new ClassLoader(ZeppelinTests.class.getClassLoader()) {
            Class<?> type() {
                return defineClass("Zeppelin.CraftTileEntity", patched, 0, patched.length);
            }
        }.type().getMethod("isSupportedTile", Object.class).invoke(null, (Object) null);
        check(says.equals(false), "no machine is none to copy: the loader answers now");
        check(ZeppelinCargoPatch.supports(type("Zeppelin/CraftTileEntity", "other", "(Ljava/lang/Object;)Z"),
                "(Ljava/lang/Object;)Z") == null, "a class without the question is left alone");
    }

    /** A ship's world finds no entities, unless Zeppelin has a search of its own. */
    public static void testAShipsWorldHasNoEntities() {
        String desc = "(Ljava/lang/Class;Leq;)Ljava/util/List;";
        byte[] grid = ZeppelinCargoPatch.empty(type("Zeppelin/BlockGrid", "size", "()I"), "a", desc);
        ClassNode node = new ClassNode();
        new ClassReader(grid).accept(node, 0);
        check(node.methods.stream().anyMatch(m -> m.name.equals("a") && m.desc.equals(desc)), "the search is there");
        check(ZeppelinCargoPatch.empty(grid, "a", desc) == null, "its own is left alone");
    }

    /** A clocker's lamp asks the loader whether the clocker stands there; a class without a lamp is left alone. */
    public static void testAClockerSwitchesWhereItStandsAlone() {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "BlockRedstoneWirelessClocker", null, "java/lang/Object", null);
        MethodVisitor set = w.visitMethod(Opcodes.ACC_PUBLIC, "setState", "(Lfd;IIIZ)V", null, null);
        set.visitCode();
        set.visitInsn(Opcodes.RETURN);
        set.visitMaxs(0, 0);
        set.visitEnd();
        byte[] half = w.toByteArray();
        check(lazuria.mods.patches.zeppelin.ClockerPlacePatch.guarded(half, "(Lfd;IIIZ)V", "(Lfd;III)Z") == null,
                "a clocker of another make is left alone");
        MethodVisitor get = w.visitMethod(Opcodes.ACC_PUBLIC, "getState", "(Lfd;III)Z", null, null);
        get.visitCode();
        get.visitInsn(Opcodes.ICONST_1);
        get.visitInsn(Opcodes.IRETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(lazuria.mods.patches.zeppelin.ClockerPlacePatch.guarded(w.toByteArray(), "(Lfd;IIIZ)V", "(Lfd;III)Z"))
                .accept(node, 0);
        long asked = node.methods.stream().filter(m -> java.util.Arrays.stream(m.instructions.toArray())
                .anyMatch(insn -> insn instanceof org.objectweb.asm.tree.MethodInsnNode
                        && ((org.objectweb.asm.tree.MethodInsnNode) insn).name.equals("stands"))).count();
        check(asked == 2, "its switch and its look at the lamp ask first: " + asked);
    }

    /** A block of a ship asks for its grid's controller in a guest's world alone; another class is left alone. */
    public static void testAGuestsShipLooksForItsGrid() {
        org.objectweb.asm.tree.FieldInsnNode world = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD,
                "Zeppelin/BlockGridEntity", "world", "Lfd;");
        org.objectweb.asm.tree.FieldInsnNode guest = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "fd", "B", "Z");
        org.objectweb.asm.tree.FieldInsnNode entities = new org.objectweb.asm.tree.FieldInsnNode(Opcodes.GETFIELD, "fd", "b",
                "Ljava/util/List;");
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC, "Zeppelin/BlockGridEntity", null, "java/lang/Object", null);
        w.visitField(Opcodes.ACC_PRIVATE, "grid", "LZeppelin/BlockGrid;", null, null).visitEnd();
        MethodVisitor get = w.visitMethod(Opcodes.ACC_PUBLIC, "getGrid", "()LZeppelin/BlockGrid;", null, null);
        get.visitCode();
        get.visitVarInsn(Opcodes.ALOAD, 0);
        get.visitFieldInsn(Opcodes.GETFIELD, "Zeppelin/BlockGridEntity", "grid", "LZeppelin/BlockGrid;");
        get.visitInsn(Opcodes.ARETURN);
        get.visitMaxs(0, 0);
        get.visitEnd();
        ClassNode node = new ClassNode();
        new ClassReader(lazuria.mods.patches.zeppelin.GuestShipPatch.joining(w.toByteArray(), world, guest, entities)).accept(node, 0);
        check(java.util.Arrays.stream(node.methods.get(0).instructions.toArray()).anyMatch(insn ->
                insn instanceof org.objectweb.asm.tree.FieldInsnNode && ((org.objectweb.asm.tree.FieldInsnNode) insn).name.equals("B")),
                "it asks whether the world is a guest's");
        check(lazuria.mods.patches.zeppelin.GuestShipPatch.joining(type("Zeppelin/BlockGrid", "size", "()I"), world, guest,
                entities) == null, "a class without a grid is left alone");
    }
}
