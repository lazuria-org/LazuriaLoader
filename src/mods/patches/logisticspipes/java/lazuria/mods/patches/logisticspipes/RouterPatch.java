package lazuria.mods.patches.logisticspipes;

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
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A Logistics Pipes pipe ({@code CoreRoutedPipe}, matched by the code it changes) ends its router as it is destroyed, but
 * has one only since its first tick or since something asked for it. One taken away before that stopped the game: a
 * guest's, whose pipe gave way to the host's. The router is asked for there too, which makes it when it is missing.
 */
public final class RouterPatch implements Adapter {
    private static final String PIPE = "buildcraft/krapht/CoreRoutedPipe";

    @Override
    public String id() {
        return "mod-patch.logistics-router";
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
        context.transforms().register("logistics-router", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                Collections.singletonList(PIPE), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "the router a pipe ends not found; left as it is"
                            : "a pipe destroyed before its first tick has a router to end"));
                    return out;
                });
    }

    /** The class with {@code destroy}'s read of the router going through {@code getRouter()}, else null. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean found = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("destroy") ? method.instructions.toArray()
                    : new AbstractInsnNode[0]) {
                if (insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).name.equals("router")) {
                    FieldInsnNode read = (FieldInsnNode) insn;
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, read.owner, "getRouter",
                            Type.getMethodDescriptor(Type.getType(read.desc)), false));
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
