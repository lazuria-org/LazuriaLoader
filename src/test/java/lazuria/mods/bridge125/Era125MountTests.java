package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.MenuSites;
import lazuria.mods.bridge125.sites.MountSites;
import lazuria.mods.bridge125.translate.Ctors;
import lazuria.mods.bridge125.translate.ModTranslation;
import lazuria.mods.bridge125.translate.MountMembers;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Dragon Mounts' members on the official Beta client: 1.2.5's model part tree, a mob's parts, death, attack and steps,
 * a mob renderer's {@code renderModel} and {@code ItemTree(id, block)} go to the bridge ({@link MountMembers},
 * {@link Ctors}), a mod mob overriding them is not refused, and Beta's chunk, mob tick, move and mob renderer ask the
 * bridge ({@link MountSites}).
 */
public final class Era125MountTests {
    private Era125MountTests() {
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

    public static void testADragonsModelAndMobMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Wyrm", null, "acq", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "build",
                "(Lho;Lqp;Lacq;Lnn;Lfe;Lpb;)V", null, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitLdcInsn("body.scale");
        m.visitInsn(Opcodes.ICONST_0);
        m.visitInsn(Opcodes.ICONST_0);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ho", "a", "(Ljava/lang/String;II)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitLdcInsn("scale");
        for (int i = 0; i < 3; i++) {
            m.visitInsn(Opcodes.FCONST_0);
        }
        for (int i = 0; i < 3; i++) {
            m.visitInsn(Opcodes.ICONST_1);
        }
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "qp", "a", "(Ljava/lang/String;FFFIII)Lqp;", false);
        m.visitInsn(Opcodes.POP);
        for (String[] field : new String[][] {{"l", "Ljava/util/List;"}, {"m", "Ljava/util/List;"},
            {"n", "Ljava/lang/String;"}}) {
            m.visitVarInsn(Opcodes.ALOAD, 1);
            m.visitFieldInsn(Opcodes.GETFIELD, "qp", field[0], field[1]);
            m.visitInsn(Opcodes.POP);
        }
        m.visitVarInsn(Opcodes.ALOAD, 2);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "acq", "c", "(Lnn;)Z", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 3);
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "nn", "Z", "()[Lnn;", false);
        m.visitInsn(Opcodes.POP);
        m.visitVarInsn(Opcodes.ALOAD, 4);
        m.visitVarInsn(Opcodes.ALOAD, 2);
        for (int i = 0; i < 6; i++) {
            m.visitInsn(Opcodes.FCONST_0);
        }
        m.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "fe", "a", "(Lacq;FFFFFF)V", false);
        m.visitTypeInsn(Opcodes.NEW, "aba");
        m.visitInsn(Opcodes.DUP);
        m.visitIntInsn(Opcodes.SIPUSH, 3000);
        m.visitVarInsn(Opcodes.ALOAD, 5);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "aba", "<init>", "(ILpb;)V", false);
        m.visitInsn(Opcodes.POP);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        for (String[] own : new String[][] {{"w_", "()V"}, {"c", "(Lnn;)Z"}, {"a", "(IIII)V"}, {"Z", "()[Lnn;"}}) {
            MethodVisitor o = w.visitMethod(Opcodes.ACC_PUBLIC, own[0], own[1], null, null);
            if (own[1].endsWith(")V")) {
                o.visitInsn(Opcodes.RETURN);
            } else if (own[1].endsWith(")Z")) {
                o.visitInsn(Opcodes.ICONST_0);
                o.visitInsn(Opcodes.IRETURN);
            } else {
                o.visitInsn(Opcodes.ACONST_NULL);
                o.visitInsn(Opcodes.ARETURN);
            }
            o.visitMaxs(0, 0);
        }
        w.visitEnd();
        ModTranslation.Result result = translate("Wyrm", w.toByteArray());
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = Era125EntityTests.calls(result, "Wyrm", "build", null);
        check(calls.containsAll(Arrays.asList("EntityModels.setTextureOffset", "Pieces.addBox", "Pieces.boxes",
                "Pieces.children", "Pieces.name", "Mounts.attack", "Mounts.parts", "Mounts.renderModel",
                "Items.treeBlock")), "the members go to the bridge: " + calls);
    }

    public static void testBetasChunkMobTickMoveAndRendererAskTheMounts() throws Exception {
        MountSites sites = new MountSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            ClassNode node = Bridge125Tests.fullNode(patched);
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m); // the patched method verifies
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/Mounts")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(Arrays.asList("added", "dying", "step", "rendered"))),
                "Beta's chunk, mob tick, move and mob renderer ask the mounts: " + asked);
    }

    /** Beta's shift-click going round again and its menu screen's click on a slot ask the bridge's menus. */
    public static void testBetasMenusAskForRetriedAndScreenClicks() throws Exception {
        MenuSites sites = new MenuSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            ClassNode node = Bridge125Tests.fullNode(patched);
            for (MethodNode m : node.methods) {
                new org.objectweb.asm.tree.analysis.Analyzer<>(new org.objectweb.asm.tree.analysis.BasicVerifier())
                        .analyze(node.name, m);
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/Menus")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(Arrays.asList("closed", "retry", "screenClick"))), "Beta's menus ask: " + asked);
    }
}
