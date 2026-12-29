package lazuria.mods.patches.aether;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** The bunny's own code for its carrier runs before its tick goes on to its parent's. */
public final class BunnyTests implements Opcodes {
    private BunnyTests() {
    }

    public static void testACarriedBunnyMovesItsCarrierBeforeItsTick() throws Exception {
        ClassNode bunny = new ClassNode();
        bunny.version = V1_5;
        bunny.name = "Bunny";
        bunny.superName = "Animal";
        MethodNode tick = new MethodNode(ACC_PUBLIC, "tick", "()V", null, null);
        tick.instructions.add(new VarInsnNode(ALOAD, 0));
        tick.instructions.add(new FieldInsnNode(GETFIELD, "Bunny", "gotrider", "Z"));
        tick.instructions.add(new InsnNode(POP));
        tick.instructions.add(new VarInsnNode(ALOAD, 0));
        tick.instructions.add(new MethodInsnNode(INVOKESPECIAL, "Animal", "tick", "()V", false));
        tick.instructions.add(new InsnNode(RETURN));
        bunny.methods.add(tick);
        if (!BunnyPatch.carries(bunny)) {
            throw new AssertionError("missed the bunny's tick");
        }
        StringBuilder calls = new StringBuilder();
        for (AbstractInsnNode i : tick.instructions.toArray()) {
            calls.append(i instanceof MethodInsnNode ? ((MethodInsnNode) i).name + " " : "");
        }
        if (!calls.toString().equals("keeps acts tick ")) {
            throw new AssertionError("it is kept from roaming, moves its carrier, and ticks: " + calls);
        }
        tick.maxStack = 4;
        tick.maxLocals = 1;
        new Analyzer<>(new BasicVerifier()).analyze(bunny.name, tick);
        bunny.accept(new ClassWriter(ClassWriter.COMPUTE_MAXS));
    }
}
