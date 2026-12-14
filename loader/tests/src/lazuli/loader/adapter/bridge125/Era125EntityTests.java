package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5 entity models and mobs on the official Beta client: a mod model's 1.2.5
 * {@code render(entity, ...)} reached from Beta's {@code render}, with the entity Beta's render
 * dispatcher records ({@link RenderSites}).
 */
public final class Era125EntityTests {
    private static final String U = "net/minecraft/unmapped/";

    private Era125EntityTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAModModelDrawsWithTheEntityBeingDrawn() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "BeeModel", null, "ho", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Lnn;FFFFFF)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        for (int local = 2; local <= 7; local++) {
            m.visitVarInsn(Opcodes.FLOAD, local);
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "ho", "a", "(Lnn;FFFFFF)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitIntInsn(Opcodes.SIPUSH, 128);
        m.visitFieldInsn(Opcodes.PUTFIELD, "BeeModel", "l", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        MethodVisitor draw = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "draw", "(Lho;Lnn;)V", null, null);
        draw.visitCode();
        draw.visitVarInsn(Opcodes.ALOAD, 0);
        draw.visitVarInsn(Opcodes.ALOAD, 1);
        for (int arg = 0; arg < 6; arg++) {
            draw.visitInsn(Opcodes.FCONST_0);
        }
        draw.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ho", "a", "(Lnn;FFFFFF)V", false);
        draw.visitInsn(Opcodes.RETURN);
        draw.visitMaxs(0, 0);
        draw.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("BeeModel.class", w.toByteArray());
        ModTranslation.Result result = Bridge125Tests.translate("clientOfficial", classes);
        check(result.problems.isEmpty(), "a mod model's 1.2.5 render is reached: " + result.problems);
        String render = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary", U + "C_36076665",
                "m_61514729", "(FFFFFF)V");
        Set<String> beta = calls(result, "BeeModel", render, "(FFFFFF)V");
        check(beta.contains("EntityModels.entity"), "Beta's render passes the entity being drawn: " + beta);
        Set<String> own = calls(result, "BeeModel", null, null);
        check(own.containsAll(java.util.Arrays.asList("EntityModels.render", "EntityModels.renderSuper",
                "EntityModels.textureWidth")), "the model's calls and texture size go to EntityModels: " + own);
    }

    public static void testBetaRecordsTheEntityItDraws() throws Exception {
        RenderSites sites = new RenderSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        java.util.Map<String, byte[]> classes = new TreeMap<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            classes.put(target + ".class", patched);
            for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/EntityModels")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(Collections.singleton("drawing")), "the dispatcher records the entity: " + asked);
        ClassLoader game = Bridge125Tests.client(classes);
        for (String target : sites.targets()) {
            try {
                Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
            } catch (ExceptionInInitializerError windowless) {
                // verified and linked; its static state wants a window
            }
        }
    }

    /** The helper calls of {@code type}'s method {@code name desc}, or of each method when {@code name} is null. */
    static Set<String> calls(ModTranslation.Result result, String type, String name, String desc) {
        Set<String> out = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get(type + ".class")).methods) {
            if (name != null && !(m.name.equals(name) && m.desc.equals(desc))) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        return out;
    }
}
