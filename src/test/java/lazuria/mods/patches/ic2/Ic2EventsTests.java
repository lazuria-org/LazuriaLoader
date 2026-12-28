package lazuria.mods.patches.ic2;

import java.util.ArrayList;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** IC2's client build tells a host's guests what its server build sends. */
public final class Ic2EventsTests {
    private Ic2EventsTests() {
    }

    public static void testEachEventAsksWhetherGuestsHearIt() throws Exception {
        for (int version : new int[] {Opcodes.V1_5, Opcodes.V1_6}) {
            ClassWriter w = new ClassWriter(0);
            w.visit(version, 1, "Net", null, "java/lang/Object", null);
            for (String method : new String[] {"updateTileEntityField(LEntity;Ljava/lang/String;)V",
                    "initiateTileEntityEvent(LEntity;IZ)V", "initiateItemEvent(LPlayer;LStack;IZ)V", "onTick(LWorld;)V"}) {
                int at = method.indexOf('(');
                MethodVisitor m = w.visitMethod(9, method.substring(0, at), method.substring(at), null, null);
                m.visitCode();
                m.visitInsn(Opcodes.RETURN);
                m.visitMaxs(0, 4);
                m.visitEnd();
            }
            w.visitEnd();
            int[] found = new int[1];
            ClassNode node = new ClassNode();
            new ClassReader(Ic2Events.open(w.toByteArray(), found)).accept(node, 0);
            List<String> told = new ArrayList<>();
            for (MethodNode m : node.methods) {
                new Analyzer<>(new BasicVerifier()).analyze(node.name, m);
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode) {
                        told.add(((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc);
                    }
                }
            }
            if (found[0] != 3 || !told.equals(java.util.Arrays.asList("field(LEntity;)V", "blockEntity(LEntity;I)Z",
                    "item(LPlayer;LStack;I)Z"))) {
                throw new AssertionError("told " + told);
            }
        }
    }
}
