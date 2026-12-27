package lazuria.mods.bridge125;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** 1.2.5's shots Beta has no constructor for. */
public final class Era125ShotTests {
    private Era125ShotTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /**
     * 1.2.5's {@code EntityArrow(world, shooter, target, speed, spread)}, which 1.2.5's {@code EntityAIArrowAttack}
     * builds for Thaumcraft's skeleton allies, is built with Beta's {@code (world, shooter)} and then aimed at the
     * target: before, the bridge stopped the Combo City host the first time an ally shot (r8-mango).
     */
    public static void testAnArrowShotAtATargetIsBuiltAndAimed() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Archer", null, "java/lang/Object", null);
        MethodVisitor fire = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "fire", "(Lxd;Lacq;Lacq;)V", null,
                null);
        fire.visitCode();
        fire.visitTypeInsn(Opcodes.NEW, "nm");
        fire.visitInsn(Opcodes.DUP);
        fire.visitVarInsn(Opcodes.ALOAD, 0);
        fire.visitVarInsn(Opcodes.ALOAD, 1);
        fire.visitVarInsn(Opcodes.ALOAD, 2);
        fire.visitLdcInsn(1.6F);
        fire.visitLdcInsn(12.0F);
        fire.visitMethodInsn(Opcodes.INVOKESPECIAL, "nm", "<init>", "(Lxd;Lacq;Lacq;FF)V", false);
        fire.visitInsn(Opcodes.POP);
        fire.visitInsn(Opcodes.RETURN);
        fire.visitMaxs(0, 0);
        fire.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("Archer.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("Archer"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "the shot translates: " + result.problems);
        Set<String> calls = Era125EntityTests.calls(result, "Archer", "fire", null);
        check(calls.containsAll(java.util.Arrays.asList("Arrows.aimTaking", "Arrows.aimed")),
                "the arrow is built with Beta's constructor and aimed: " + calls);
        check(!calls.contains("Vanilla.stop"), "the shot does not stop the game: " + calls);
        ClassNode node = Bridge125Tests.fullNode(result.entries.get("Archer.class"));
        for (MethodNode m : node.methods) {
            new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
        }
    }
}
