package lazuli.loader.adapter.bridge125;

import java.util.Arrays;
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
 * The 1.2.5 members Thaumcraft reaches ({@link ThaumcraftMembers}) and the overrides Beta is given to call: a mob's
 * armor ({@link MobArmor}) and a mob renderer's render pass ({@link OverrideAdapters}).
 */
public final class Era125ThaumcraftTests {
    private Era125ThaumcraftTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static ModTranslation.Result translate(String name, byte[] bytes) throws Exception {
        return ModTranslation.translate(new TreeMap<>(Collections.singletonMap(name + ".class", bytes)),
                Collections.<String>emptyList(), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
    }

    private static Set<String> calls(ModTranslation.Result result, String name) {
        Set<String> calls = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get(name + ".class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        return calls;
    }

    /** A mod tile asking the moon, a clamp, a stack's enchantability and a player's speed reaches the bridge. */
    public static void testAModsWorldEnchantAndPlayerMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "MoonTile", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "tick", "(Lxd;Laan;Lyw;)V", null,
                null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitInsn(Opcodes.FCONST_0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "xd", "d", "(F)I", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.FCONST_1);
        m.visitInsn(Opcodes.FCONST_0);
        m.visitInsn(Opcodes.FCONST_2);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, "gk", "a", "(FFF)F", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "aan", "t", "()Z", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitFieldInsn(Opcodes.GETFIELD, "yw", "aX", "F");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = translate("MoonTile", w.toByteArray());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        check(calls(result, "MoonTile").containsAll(Arrays.asList("Skies.moonPhase", "Maths.clamp",
                "Enchants.isEnchantable", "Players.groundSpeed")), "the members go to the bridge: "
                + calls(result, "MoonTile"));
    }

    /** A mod mob's armor gets Beta's applyDamage, and a mod renderer's pass number answers Beta's bindTexture. */
    public static void testBetaAsksAModMobsArmorAndRenderPass() throws Exception {
        ClassWriter mob = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        mob.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "ArmoredMob", null, "acq", null);
        MethodVisitor armor = mob.visitMethod(Opcodes.ACC_PUBLIC, "au", "()I", null, null);
        armor.visitIntInsn(Opcodes.BIPUSH, 4);
        armor.visitInsn(Opcodes.IRETURN);
        armor.visitMaxs(0, 0);
        mob.visitEnd();
        ModTranslation.Result result = translate("ArmoredMob", mob.toByteArray());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        check(calls(result, "ArmoredMob").contains("Mobs.armored"), "Beta's applyDamage asks the armor: "
                + calls(result, "ArmoredMob"));
        ClassWriter renderer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        renderer.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "GlowRenderer", null, "fe", null);
        MethodVisitor pass = renderer.visitMethod(Opcodes.ACC_PUBLIC, "b", "(Lacq;IF)I", null, null);
        pass.visitInsn(Opcodes.ICONST_M1);
        pass.visitInsn(Opcodes.IRETURN);
        pass.visitMaxs(0, 0);
        renderer.visitEnd();
        result = translate("GlowRenderer", renderer.toByteArray());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        String bind = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary",
                "net/minecraft/unmapped/C_71252617", "m_06181004",
                "(Lnet/minecraft/unmapped/C_74425583;IF)Z");
        boolean adapted = false;
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("GlowRenderer.class")).methods) {
            adapted |= m.name.equals(bind) && m.desc.endsWith("IF)Z");
        }
        check(adapted, "Beta's bindTexture asks the mod's render pass");
    }
}
