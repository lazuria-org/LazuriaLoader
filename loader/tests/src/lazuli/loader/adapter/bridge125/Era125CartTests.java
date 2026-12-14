package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.2.5's minecart on the official Beta client: a mod cart's calls of Forge's cart members sent
 * to the bridge ({@link CartMembers}).
 */
public final class Era125CartTests {
    private Era125CartTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A mod cart's override of Forge's hooks is called, and its calls of Forge's cart members go to the bridge. */
    public static void testAModCartsForgeMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "SpeedCart", null, "ama", null);
        MethodVisitor ridden = w.visitMethod(Opcodes.ACC_PUBLIC, "canBeRidden", "()Z", null, null);
        ridden.visitInsn(Opcodes.ICONST_1);
        ridden.visitInsn(Opcodes.IRETURN);
        ridden.visitMaxs(0, 0);
        MethodVisitor speed = w.visitMethod(Opcodes.ACC_PUBLIC, "getMaxSpeedRail", "()F", null, null);
        speed.visitVarInsn(Opcodes.ALOAD, 0);
        speed.visitMethodInsn(Opcodes.INVOKESPECIAL, "ama", "getMaxSpeedRail", "()F", false);
        speed.visitVarInsn(Opcodes.ALOAD, 0);
        speed.visitLdcInsn(0.6F);
        speed.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "SpeedCart", "setMaxSpeedAirLateral", "(F)V", false);
        speed.visitFieldInsn(Opcodes.GETSTATIC, "ama", "defaultMaxSpeedRail", "F");
        speed.visitInsn(Opcodes.FADD);
        speed.visitVarInsn(Opcodes.ALOAD, 0);
        speed.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ama", "o", "()I", false);
        speed.visitInsn(Opcodes.I2F);
        speed.visitInsn(Opcodes.FADD);
        speed.visitInsn(Opcodes.FRETURN);
        speed.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = ModTranslation.translate(new TreeMap<>(Collections.singletonMap(
                "SpeedCart.class", w.toByteArray())), Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("SpeedCart.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        check(calls.containsAll(new TreeSet<>(java.util.Arrays.asList("Carts.getMaxSpeedRailSuper",
                "CartSpeeds.setMaxSpeedAirLateral", "CartSpeeds.defaultMaxSpeedRail", "Carts.getDamage"))),
                "the Forge cart members go to the bridge: " + calls);
    }
}
