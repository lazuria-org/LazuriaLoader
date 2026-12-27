package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.MobSites;
import lazuria.mods.bridge125.translate.MobAiMembers;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5's mob AI on the official Beta client: a mod mob's goal selectors, navigation and target members go to the
 * bridge ({@link MobAiMembers}), and Beta's mob tick asks the bridge for the AI tick ({@link MobSites}).
 */
public final class Era125MobAiTests {
    private Era125MobAiTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A mod mob that turns the AI on and fills its goal selector reaches the bridge's AI (the goal selectors and navigation are 1.2.5-only classes the fixture lacks), and is not refused. */
    public static void testAModMobsAiMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "WispMob", null, "acq", null);
        MethodVisitor enabled = w.visitMethod(Opcodes.ACC_PUBLIC, "b_", "()Z", null, null);
        enabled.visitInsn(Opcodes.ICONST_1);
        enabled.visitInsn(Opcodes.IRETURN);
        enabled.visitMaxs(0, 0);
        MethodVisitor tick = w.visitMethod(Opcodes.ACC_PUBLIC, "g", "()V", null, null);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "WispMob", "aT", "()Lacq;", false);
        tick.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "WispMob", "c", "(Lacq;)V", false);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitMethodInsn(Opcodes.INVOKESPECIAL, "acq", "g", "()V", false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = ModTranslation.translate(new TreeMap<>(Collections.singletonMap(
                "WispMob.class", w.toByteArray())), Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("WispMob.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        check(calls.containsAll(new TreeSet<>(Arrays.asList("MobAi.mobAiTickSuper",
                "MobTargets.getAttackTarget", "MobTargets.setAttackTarget"))), "the mob AI members go to the bridge: " + calls);
    }

    /** Beta's mob tick asks the bridge for its AI tick, once. */
    public static void testBetaMobTickAsksTheBridgeForTheAiTick() throws Exception {
        MobSites sites = new MobSites(Bridge125Tests.mappings("clientOfficial"));
        int asked = 0;
        for (String target : sites.targets()) {
            ClassNode node = Bridge125Tests.fullNode(sites.transform(target,
                    Bridge125Tests.game("clientOfficial").get(target)));
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("api/era/MobAi")) {
                        asked++;
                    }
                }
            }
        }
        check(asked == 1, "Beta's mob tick asks the bridge's AI tick once: " + asked);
    }
}
