package lazuria.mods.bridge125;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.BlockEntitySites;
import lazuria.mods.bridge125.sites.CartSites;
import lazuria.mods.bridge125.sites.EntitySites;
import lazuria.mods.bridge125.sites.DamageSites;
import lazuria.mods.bridge125.sites.FireSites;
import lazuria.mods.bridge125.sites.MobSites;
import lazuria.mods.bridge125.sites.BowSite;
import lazuria.mods.bridge125.sites.TickSite;
import lazuria.mods.bridge125.translate.CartMembers;
import lazuria.mods.bridge125.translate.ModTranslation;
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

    /**
     * A jar-mod's minecart tick whose interpolating branch jumps to the last return with doubles in locals 1
     * to 3 (a classic pack's cart fix) still verifies: the end of the tick reads the rail's place from copies the
     * patch keeps, while Beta's own tick reads locals 1 to 3.
     */
    public static void testAJarModTickThatMeetsAtItsReturnVerifies() throws Exception {
        CartSites sites = new CartSites(Bridge125Tests.mappings("clientOfficial"));
        String cart = sites.cart();
        byte[] official = Bridge125Tests.game("clientOfficial").get(cart);
        check(updatedReads(sites.transform(cart, official), cart) == 1, "Beta's tick passes locals 1 to 3");
        ClassNode node = Bridge125Tests.fullNode(official);
        MethodNode tick = null;
        for (MethodNode m : node.methods) {
            tick = m.name.equals("w_") && m.desc.equals("()V") ? m : tick;
        }
        AbstractInsnNode first = null;
        AbstractInsnNode last = null;
        for (AbstractInsnNode insn : tick.instructions) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                first = first == null ? insn : first;
                last = insn;
            }
        }
        org.objectweb.asm.tree.LabelNode end = new org.objectweb.asm.tree.LabelNode();
        tick.instructions.insertBefore(last, end);
        tick.instructions.set(first, new org.objectweb.asm.tree.JumpInsnNode(Opcodes.GOTO, end));
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, sig, ex)) {
                    @Override
                    public void visitFrame(int type, int locals, Object[] local, int stack, Object[] onStack) {
                    }
                };
            }
        });
        int read = updatedReads(sites.transform(cart, writer.toByteArray()), cart);
        check(read > 3, "the jar-mod's tick passes the copies, from local " + read);
    }

    /** The first local the patched tick passes to {@code CartEvents.updated}, after verifying the class. */
    private static int updatedReads(byte[] patched, String cart) throws Exception {
        ClassNode node = Bridge125Tests.fullNode(patched);
        int read = -1;
        for (MethodNode m : node.methods) {
            new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                    .analyze(cart, m);
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("updated")) {
                    AbstractInsnNode x = insn.getPrevious().getPrevious().getPrevious();
                    read = ((org.objectweb.asm.tree.VarInsnNode) x).var;
                }
            }
        }
        return read;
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
        lazuria.api.Mappings mappings = Bridge125Tests.mappings("clientOfficial");
        Map<String, Integer> asked = new TreeMap<>();
        lazuria.api.ClassTransform[] all = {new BlockEntitySites(mappings), new FireSites(mappings),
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
        check(asked.get("holds") == 1 && asked.get("has") == 1 && asked.get("placedInTick") == 1 && asked.get("cleaned") == 1
                && asked.get("removedInTick") == 1
                && asked.get("chance") == 3
                && asked.get("written") == 1 && asked.get("read") == 1 && asked.get("ladder") == 1,
                "Beta's chunk, fire, entities and climbing ask the bridge: " + asked);
    }

    /** Each of Beta's own hits names 1.2.5's cause: seven kinds without an attacker and the explosion, missiles, strikes. */
    public static void testBetasHitsNameTheirCause() throws Exception {
        DamageSites sites = new DamageSites(Bridge125Tests.mappings("clientOfficial"));
        Map<String, Integer> asked = new TreeMap<>();
        for (String target : sites.targets()) {
            ClassNode node = Bridge125Tests.fullNode(sites.transform(target,
                    Bridge125Tests.game("clientOfficial").get(target)));
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m);
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/Causes")) {
                        asked.merge(((MethodInsnNode) insn).name, 1, Integer::sum);
                    }
                }
            }
        }
        check(asked.toString().equals("{hit=9, shot=5, struck=4}"), "Beta's hits name their cause: " + asked);
    }

    /** Forge starts its tick handlers before the game's tick: the head of Beta's asks the bridge, once. */
    public static void testTheGamesTickStartsTheHandlers() throws Exception {
        TickSite site = new TickSite(Bridge125Tests.mappings("clientOfficial"));
        String target = site.targets().iterator().next();
        int asked = 0;
        for (MethodNode m : Bridge125Tests.fullNode(site.transform(target, Bridge125Tests.game("clientOfficial")
                .get(target))).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                asked += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("tickStart") ? 1 : 0;
            }
        }
        check(asked == 1, "the tick starts the handlers: " + asked);
    }

    /** Beta's bow asks the bridge before it shoots, once: a mod's own is drawn. */
    public static void testBetasBowLetsAModsBowBeDrawn() throws Exception {
        BowSite site = new BowSite(Bridge125Tests.mappings("clientOfficial"));
        String target = site.targets().iterator().next();
        int asked = 0;
        for (MethodNode m : Bridge125Tests.fullNode(site.transform(target, Bridge125Tests.game("clientOfficial")
                .get(target))).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                asked += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("drawn") ? 1 : 0;
            }
        }
        check(asked == 1, "the bow asks whether it is drawn: " + asked);
        check(site.transform(target, Bridge125Tests.game("clientOfficial").get("nu")) == null,
                "an overlay without the bow use must report a miss");
    }
}
