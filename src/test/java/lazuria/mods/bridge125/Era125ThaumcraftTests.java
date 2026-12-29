package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.ForgeSites;
import lazuria.mods.bridge125.sites.RenderSites;
import lazuria.mods.bridge125.translate.MobArmor;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.bridge125.translate.MountMembers;
import lazuria.mods.bridge125.translate.OverrideAdapters;
import lazuria.mods.bridge125.translate.ThaumcraftMembers;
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

    /** The two numbers a mob is pushed by go through the bridge once each, the ground's first, not those of water and lava. */
    public static void testAModsBootsSetTheSpeedOfAWalk() throws Exception {
        lazuria.mods.bridge125.sites.WalkSites sites = new lazuria.mods.bridge125.sites.WalkSites(
                Bridge125Tests.mappings("clientOfficial"));
        for (String target : sites.targets()) {
            java.util.List<String> asked = new java.util.ArrayList<>();
            int own = 0;
            for (MethodNode m : Bridge125Tests.fullNode(sites.transform(target, Bridge125Tests.game("clientOfficial")
                    .get(target))).methods) {
                java.util.List<String> here = new java.util.ArrayList<>();
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("moves/Walk")) {
                        here.add(((MethodInsnNode) insn).name);
                    }
                    own += insn instanceof org.objectweb.asm.tree.LdcInsnNode && here.isEmpty()
                            && Float.valueOf(0.02f).equals(((org.objectweb.asm.tree.LdcInsnNode) insn).cst)
                            && m.desc.equals("(FF)V") ? 1 : 0;
                }
                asked.addAll(here);
            }
            check(asked.equals(Arrays.asList("ground", "air")), "asked: " + asked);
            check(own == 2, "water and lava keep Beta's: " + own);
        }
    }

    /** Thaumcraft's lightning seal slows by its runes, its mask of cruelty so far that a mob steps back. */
    public static void testSpeedAndSlownessChangeAWalk() throws Exception {
        java.lang.reflect.Method pace = Bridge125Tests.client(java.util.Collections.<String, byte[]>emptyMap())
                .loadClass("lazuria.mods.bridge125.api.era.MobEffects")
                .getMethod("pace", int.class, int.class);
        float[][] walks = {{0, 0, 1}, {1, 0, 1.2f}, {2, 0, 1.4f}, {0, 1, 0.85f}, {0, 5, 0.25f}, {0, 7, -0.05f}, {1, 5, 0.3f}};
        for (float[] walk : walks) {
            float told = (Float) pace.invoke(null, (int) walk[0], (int) walk[1]);
            check(Math.abs(told - walk[2]) < 1e-6, "speed " + walk[0] + ", slowness " + walk[1] + ": " + told);
        }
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

    /**
     * Beta's block entity placement skips a mod block's missing block entity ({@link ForgeSites}), and the end of
     * each drawn frame ticks the per-frame hooks ({@link RenderSites}).
     */
    public static void testBetaSetsOnlyAMadeBlockEntityAndTicksEachFrame() throws Exception {
        lazuria.api.Mappings mappings = Bridge125Tests.mappings("clientOfficial");
        Set<String> asked = new TreeSet<>();
        lazuria.api.ClassTransform[] all = {new ForgeSites(mappings), new RenderSites(mappings)};
        java.util.List<Set<String>> targets = Arrays.asList(new ForgeSites(mappings).targets(),
                new RenderSites(mappings).targets());
        for (int i = 0; i < all.length; i++) {
            for (String target : targets.get(i)) {
                org.objectweb.asm.tree.ClassNode node = Bridge125Tests.fullNode(all[i].transform(target,
                        Bridge125Tests.game("clientOfficial").get(target)));
                for (MethodNode m : node.methods) {
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                            MethodInsnNode call = (MethodInsnNode) insn;
                            asked.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                        }
                    }
                }
            }
        }
        check(asked.containsAll(Arrays.asList("Blocks.placed", "Blocks.setPlaced", "Callbacks.frame")),
                "Beta asks the bridge: " + asked);
    }

    /** A jar-mod's Forge for Beta compiles chunks: a 1.2.5 block answers whether it draws in the pass ({@link RenderSites}). */
    public static void testA125BlockDrawsInThePassesItNamesUnderForgeForBeta() throws Exception {
        lazuria.api.Mappings m = Bridge125Tests.mappings("clientOfficial");
        String u = "net/minecraft/unmapped/";
        String chunk = m.mapClass("intermediary", u + "C_68333747");
        String block = m.mapClass("intermediary", u + "C_81592558");
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, chunk, null, "java/lang/Object", null);
        MethodVisitor v = w.visitMethod(Opcodes.ACC_PUBLIC, m.mapMethod("intermediary", u + "C_68333747", "m_09308913",
                "()V"), "()V", null, null);
        v.visitInsn(Opcodes.ICONST_0);
        v.visitVarInsn(Opcodes.ISTORE, 11);
        v.visitInsn(Opcodes.ACONST_NULL);
        v.visitMethodInsn(Opcodes.INVOKEVIRTUAL, block, m.mapMethod("intermediary", u + "C_81592558", "m_52943252", "()I"),
                "()I", false);
        v.visitInsn(Opcodes.POP);
        v.visitInsn(Opcodes.ACONST_NULL);
        v.visitVarInsn(Opcodes.ILOAD, 11);
        v.visitMethodInsn(Opcodes.INVOKESTATIC, "forge/ForgeHooksClient", "canRenderInPass", "(L" + block + ";I)Z", false);
        v.visitInsn(Opcodes.POP);
        v.visitInsn(Opcodes.RETURN);
        v.visitMaxs(0, 0);
        w.visitEnd();
        java.util.List<String> calls = new java.util.ArrayList<>();
        for (MethodNode n : Bridge125Tests.fullNode(new RenderSites(m).transform(chunk, w.toByteArray())).methods) {
            for (AbstractInsnNode insn : n.instructions) {
                if (insn instanceof MethodInsnNode) {
                    calls.add(((MethodInsnNode) insn).name);
                }
            }
        }
        check(calls.equals(Arrays.asList("ownLayer", "canRenderInPass", "draws", "end")), "calls " + calls);
    }

    /** Dragon Mounts' vector, nearest entity, armor value and move speed members reach the bridge ({@link MountMembers}). */
    public static void testAModMountsMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Flight", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "steer", "(Lbo;Lacq;)V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "bo", "b", "(Lbo;)D", false);
        m.visitInsn(Opcodes.POP2);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "acq", "au", "()I", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitFieldInsn(Opcodes.GETFIELD, "acq", "bt", "F");
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = translate("Flight", w.toByteArray());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        check(calls(result, "Flight").containsAll(Arrays.asList("Maths.dot", "Mobs.armorProtection", "Mobs.moveSpeed")),
                "the members go to the bridge: " + calls(result, "Flight"));
    }
}
