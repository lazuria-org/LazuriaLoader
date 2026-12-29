package lazuria.mods.bridge125;

import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.jar125.VanillaAi;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod mob built on a game mob whose 1.2.5 AI is on gets that mob's 1.2.5 AI tasks (VanillaAi). */
public final class Era125VanillaAiTests {
    private Era125VanillaAiTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** The zombie's constructor after its parent's call becomes a static start(mob, world); the parent call is gone. */
    public static void testTheParentsConstructorBecomesItsStarter() throws Exception {
        byte[] made = VanillaAi.starter("ajg", mob("ajg", "yy", true));
        ClassNode node = new ClassNode();
        new ClassReader(made).accept(node, 0);
        check(node.name.equals("lazuria/bridge125/ai125/Start_ajg") && node.methods.size() == 1, node.name);
        MethodNode start = node.methods.get(0);
        check(start.name.equals("start") && start.desc.equals("(Lajg;Lxd;)V")
                && (start.access & Opcodes.ACC_STATIC) != 0, start.desc);
        StringBuilder code = new StringBuilder();
        for (AbstractInsnNode insn : start.instructions) {
            code.append(insn.getOpcode()).append(' ');
        }
        check(code.toString().equals(Opcodes.ALOAD + " " + Opcodes.ICONST_4 + " " + Opcodes.PUTFIELD + " "
                + Opcodes.RETURN + " "), code.toString());
    }

    /** Only a parent whose isAIEnabled() answers true, its own or inherited, is started. */
    public static void testOnlyAParentWithTheAiOnIsStarted() throws Exception {
        Map<String, byte[]> jar = new HashMap<>();
        jar.put("ajg.class", mob("ajg", "yy", true));
        jar.put("yy.class", mob("yy", "acq", false));
        jar.put("sub.class", mob("sub", "ajg", null));
        Game125 game = Game125.of(jar);
        check(VanillaAi.enabled("ajg", game) && VanillaAi.enabled("sub", game), "the zombie's AI is on");
        check(!VanillaAi.enabled("yy", game) && !VanillaAi.enabled("zz", game), "a mob without it is off");
        java.util.List<byte[]> mods = java.util.Arrays.asList(mob("thaum/Brainy", "ajg", null),
                mob("thaum/Grub", "yy", null), mob("thaum/Sub", "thaum/Brainy", null));
        check(VanillaAi.parents(mods, n -> n.startsWith("thaum/"), game).toString().equals("[ajg]"),
                VanillaAi.parents(mods, n -> n.startsWith("thaum/"), game).toString());
    }

    /** A mod that gives any mob a goal selector may give one to a monster of the game's: each whose AI is on has its starter. */
    public static void testAModThatGivesAMobItsGoalsStartsTheGamesMonsters() throws Exception {
        Map<String, byte[]> jar = new HashMap<>();
        jar.put("ajg.class", mob("ajg", "yy", true));
        jar.put("xr.class", mob("xr", "yy", true));
        jar.put("jg.class", mob("jg", "yy", false));
        jar.put("yy.class", mob("yy", "acq", false));
        jar.put("cow.class", mob("cow", "fx", true));
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "Core", null, "java/lang/Object", null);
        MethodVisitor confuse = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "confuse", "(Lacq;Lnb;)V", null, null);
        confuse.visitVarInsn(Opcodes.ALOAD, 0);
        confuse.visitVarInsn(Opcodes.ALOAD, 1);
        confuse.visitFieldInsn(Opcodes.PUTFIELD, "acq", "bU", "Lnb;");
        confuse.visitInsn(Opcodes.RETURN);
        confuse.visitMaxs(0, 0);
        w.visitEnd();
        String started = VanillaAi.parents(java.util.Collections.singletonList(w.toByteArray()), n -> n.equals("Core"),
                Game125.of(jar)).toString();
        check(started.equals("[ajg, xr]"), started);
    }

    /** A mob class: its constructor calls the parent's, then sets a field; {@code ai} is isAIEnabled's answer. */
    private static byte[] mob(String name, String parent, Boolean ai) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, name, null, parent, null);
        MethodVisitor m = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lxd;)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "(Lxd;)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.ICONST_4);
        m.visitFieldInsn(Opcodes.PUTFIELD, name, "c", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        if (ai != null) {
            MethodVisitor b = writer.visitMethod(Opcodes.ACC_PUBLIC, "b_", "()Z", null, null);
            b.visitCode();
            b.visitInsn(ai ? Opcodes.ICONST_1 : Opcodes.ICONST_0);
            b.visitInsn(Opcodes.IRETURN);
            b.visitMaxs(0, 0);
            b.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
