package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Forge 1.2.5's minecart on the official Beta client: Beta's minecart and rails patched to ask the
 * bridge's cart and rail hooks ({@link CartSites}), and a mod cart's calls of Forge's cart members
 * sent to the bridge ({@link CartMembers}).
 */
public final class Era125CartTests {
    private Era125CartTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testBetaMinecartAndRailsAskTheForgeCartHooks() throws Exception {
        CartSites sites = new CartSites(Bridge125Tests.mappings("clientOfficial"));
        Map<String, Integer> asked = new TreeMap<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            ClassNode node = Bridge125Tests.fullNode(patched);
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m);
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                        asked.merge(((MethodInsnNode) insn).name, 1, Integer::sum);
                    }
                }
            }
        }
        check(asked.get("kind") >= 8 && asked.get("maxSpeed") == 1 && asked.get("drag") == 4
                && asked.get("airDrag") == 3 && asked.get("passed") == 1 && asked.get("updated") == 1
                && asked.get("interacted") == 1 && asked.get("collided") == 1 && asked.get("box") == 1
                && asked.get("bounds") == 1 && asked.get("near") == 1 && asked.get("dropped") == 3
                && asked.get("onRail") == 3 && asked.get("shape") == 4 && asked.get("masks") == 3
                && asked.get("isRail") == 2 && asked.get("straight") == 1 && asked.get("slope") == 8,
                "Beta's minecart and rails ask the bridge's cart hooks: " + asked);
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

    /** Beta's chunk, fire, entity saving and climbing ask Forge's block entity, fire, entity data and ladder hooks. */
    public static void testBetaChunkFireAndEntitiesAskForgesHooks() throws Exception {
        lazuli.loader.spi.Mappings mappings = Bridge125Tests.mappings("clientOfficial");
        Map<String, Integer> asked = new TreeMap<>();
        lazuli.loader.spi.ClassTransform[] all = {new BlockEntitySites(mappings), new FireSites(mappings),
            new EntitySites(mappings), new MobSites(mappings)};
        java.util.List<Set<String>> targets = java.util.Arrays.asList(new BlockEntitySites(mappings).targets(),
                new FireSites(mappings).targets(), new EntitySites(mappings).targets(), new MobSites(mappings).targets());
        for (int i = 0; i < all.length; i++) {
            for (String target : targets.get(i)) {
                ClassNode node = Bridge125Tests.fullNode(all[i].transform(target,
                        Bridge125Tests.game("clientOfficial").get(target)));
                for (MethodNode m : node.methods) {
                    new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                            .analyze(node.name, m);
                    for (AbstractInsnNode insn : m.instructions) {
                        if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                            asked.merge(((MethodInsnNode) insn).name, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        check(asked.get("holds") == 1 && asked.get("has") == 1 && asked.get("chance") == 3
                && asked.get("written") == 1 && asked.get("read") == 1 && asked.get("ladder") == 1,
                "Beta's chunk, fire, entities and climbing ask the bridge: " + asked);
    }
}
