package lazuria.mods.stationapi.compat.blocks;

import java.nio.charset.StandardCharsets;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Slot 0 of the game's block table when ModLoader and StationAPI share the game (docs/resolver/worlds.md,
 * "Block storage"): StationAPI keeps its air block there, and its flattened chunks look the air up by that
 * slot whenever a block is set to 0. A classic mod that empties the slot ({@code Block.BY_ID[0] = null}: Single
 * Player Commands does it as a player starts) would leave StationAPI no air, so that one store is taken out of
 * the classic mod's code; it still finds no block of its own there.
 */
public final class ClassicAir {
    private static final String BLOCK = "net/minecraft/unmapped/C_81592558";
    private static final String BY_ID = "f_44428008";
    private static final byte[] NAME = BY_ID.getBytes(StandardCharsets.UTF_8);

    private ClassicAir() {
    }

    /** Whether the class names the block table at all: a cheap test before {@link #patch}. */
    public static boolean applies(byte[] bytes) {
        outer:
        for (int i = 0; i + NAME.length <= bytes.length; i++) {
            for (int j = 0; j < NAME.length; j++) {
                if (bytes[i + j] != NAME[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    /** The class without its stores of null into slot 0 of the block table; null when it has none. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int removed = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (emptiesAir(insn)) {
                    AbstractInsnNode index = insn.getNext();
                    AbstractInsnNode value = index.getNext();
                    method.instructions.remove(value.getNext());
                    method.instructions.remove(value);
                    method.instructions.remove(index);
                    method.instructions.remove(insn);
                    removed++;
                }
            }
        }
        if (removed == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** {@code GETSTATIC Block.BY_ID; ICONST_0; ACONST_NULL; AASTORE}. */
    static boolean emptiesAir(AbstractInsnNode insn) {
        if (insn.getOpcode() != Opcodes.GETSTATIC || !((FieldInsnNode) insn).owner.equals(BLOCK)
                || !((FieldInsnNode) insn).name.equals(BY_ID)) {
            return false;
        }
        AbstractInsnNode index = insn.getNext();
        AbstractInsnNode value = index == null ? null : index.getNext();
        AbstractInsnNode store = value == null ? null : value.getNext();
        return index.getOpcode() == Opcodes.ICONST_0 && value.getOpcode() == Opcodes.ACONST_NULL && store != null
                && store.getOpcode() == Opcodes.AASTORE;
    }
}
