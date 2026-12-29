package lazuria.mods.bridge125;

import lazuria.mods.patches.ic2.TeleporterPatch;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

public final class Era125TeleporterTests {
    private Era125TeleporterTests() {
    }

    public static void testAnUnloadedPartnerCannotEraseTheLink() throws Exception {
        for (boolean remote : new boolean[] {true, false}) {
            ClassNode node = new ClassNode();
            node.name = "test/" + (remote ? "ItemFrequencyTransmitter" : "TileEntityTeleporter");
            MethodNode m = new MethodNode();
            node.methods.add(m);
            LabelNode wait = new LabelNode();
            if (remote) {
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "Test", "isSimulating", "()Z", false));
            } else {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
                m.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, "targetSet", "Z"));
            }
            m.instructions.add(new JumpInsnNode(Opcodes.IFEQ, wait));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "Test", "getOrLoadChunk", "()Llm;", false));
            VarInsnNode chunk = new VarInsnNode(Opcodes.ASTORE, remote ? 15 : 1);
            m.instructions.add(chunk);
            InsnNode validate = new InsnNode(Opcodes.NOP);
            m.instructions.add(validate);
            m.instructions.add(wait);
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            if (!TeleporterPatch.waitForChunk(node, Bridge125Tests.mappings("clientOfficial"))) {
                throw new AssertionError("no chunk check");
            }
            JumpInsnNode test = (JumpInsnNode) validate.getPrevious();
            TypeInsnNode empty = (TypeInsnNode) test.getPrevious();
            if (test.getOpcode() != Opcodes.IFNE || test.label != wait || !empty.desc.equals("li")
                    || ((VarInsnNode) empty.getPrevious()).var != chunk.var
                    || ((JumpInsnNode) chunk.getNext().getNext()).label != wait) {
                throw new AssertionError("only a real chunk can change the target");
            }
        }
    }
}
