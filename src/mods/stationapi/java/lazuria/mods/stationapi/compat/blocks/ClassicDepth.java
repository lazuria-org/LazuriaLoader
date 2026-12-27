package lazuria.mods.stationapi.compat.blocks;

import java.nio.charset.StandardCharsets;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A classic mod's block read below a chunk (docs/resolver/worlds.md, "Block storage"): Beta's chunk answers a
 * height under 0 with the exception of its block array's negative index, StationAPI's flattened chunk with air.
 * A classic mod may count on the stop: Millenaire scans a village's columns up to 127 with a byte, which wraps
 * to -128; on Beta the exception ends the scan and the village is given up, with air the scan never ends and the
 * world never opens. The read in the mod's code checks the height first, as Beta's array does.
 */
public final class ClassicDepth {
    private static final String CHUNK = "net/minecraft/unmapped/C_14917579";
    private static final String BLOCK_ID = "m_55540380";
    private static final byte[] NAME = BLOCK_ID.getBytes(StandardCharsets.UTF_8);
    private static final String SELF = ClassicDepth.class.getName().replace('.', '/');

    private ClassicDepth() {
    }

    /** The class with its chunk block reads checked; null when it has none. */
    public static byte[] patch(byte[] bytes) {
        if (!new String(bytes, StandardCharsets.ISO_8859_1).contains(new String(NAME, StandardCharsets.ISO_8859_1))) {
            return null;
        }
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int reads = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (readsChunk(insn)) {
                    // (chunk, x, y, z): the check takes copies of y and z
                    method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP2));
                    method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "check",
                            "(II)V", false));
                    reads++;
                }
            }
        }
        if (reads == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean readsChunk(AbstractInsnNode insn) {
        return insn.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals(CHUNK)
                && ((MethodInsnNode) insn).name.equals(BLOCK_ID) && ((MethodInsnNode) insn).desc.equals("(III)I");
    }

    /** Beta's {@code blocks[x << 11 | z << 7 | y]}: a y under 0 makes the index negative whatever x and z are. */
    public static void check(int y, int z) {
        if (y < 0) {
            throw new ArrayIndexOutOfBoundsException(z << 7 | y);
        }
    }
}
