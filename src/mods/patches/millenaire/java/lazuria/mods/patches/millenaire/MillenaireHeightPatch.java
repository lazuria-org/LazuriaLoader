package lazuria.mods.patches.millenaire;

import java.util.Collections;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Millenaire 0.9 ({@code MLWorldInfo.updateChunk}, matched by the code it changes) looks at the ground of a village it may
 * build from 25 blocks under it to 25 over it, 127 at most, and counts the height in a byte. Over ground at 102 or
 * higher the count passes 127, which is -128 in a byte, and never ends: a world with a hill that high stopped for good
 * as it was made. The top is 126 here, so the count ends.
 */
public final class MillenaireHeightPatch implements Adapter {
    private static final String WORLD_INFO = "MLWorldInfo";

    @Override
    public String id() {
        return "mod-patch.millenaire-height";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        context.transforms().register("millenaire-height", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(WORLD_INFO), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "Millenaire's count of a village's heights not found; left as it is"
                            : "Millenaire's count of a village's heights ends under the sky"));
                    return out;
                });
    }

    /** The class with {@code updateChunk}'s highest height one lower, or null when it has none. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean found = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("updateChunk") ? method.instructions.toArray()
                    : new AbstractInsnNode[0]) {
                if (insn.getOpcode() == Opcodes.BIPUSH && ((IntInsnNode) insn).operand == Byte.MAX_VALUE) {
                    ((IntInsnNode) insn).operand = Byte.MAX_VALUE - 1;
                    found = true;
                }
            }
        }
        if (!found) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }
}
