package lazuli.loader.modpatch.millenaire;

import java.util.Collections;
import lazuli.loader.spi.Adapter;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.Claim;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Environment;
import lazuli.loader.spi.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MangoPack's Millenaire 0.9 ("Mango Fix", {@code mod_Millenaire}, matched by its archive's SHA-256) checks, as it
 * starts, that the block at its configured building block number is its own ({@code blocksList[id].getClass()}),
 * and logs a clash when it is not. MangoPack's ID Resolver gives its building block another number and IC2's rubber
 * leaves sit on the configured one, so the check always logs. When the same-mod rule leaves classic IC2 out (another
 * copy of IC2 chosen) the number holds no block, and the check stops the start on the empty slot. With several
 * ecosystems this patch reads an empty slot as the clash it is: Millenaire logs it as with IC2 there and starts.
 * Alone the mod is unchanged.
 */
public final class MillenaireBlockCheckPatch implements Adapter {
    private static final String JAR_SHA256 = "981382c2b0ab1a2b30a374c7ccfb0488a6acb04a4ee82d2385dbbd914af6077a";
    private static final String MOD = "mod_Millenaire";
    private static final String SELF = MillenaireBlockCheckPatch.class.getName().replace('.', '/');

    @Override
    public String id() {
        return "mod-patch.millenaire-block-check";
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
        if (System.getProperty("lazuli.loader.resolve.ids") == null
                || context.archives().stream().noneMatch(a -> a.sha256().equals(JAR_SHA256))) {
            return;
        }
        context.transforms().register("millenaire-block-check", ClassTransform.Phase.PATCH, 0,
                ClassTransform.Scope.MOD, Collections.singletonList(MOD), (name, bytes) -> {
                    byte[] out = patch(bytes);
                    context.diagnostics().log(out == null ? Severity.WARNING : Severity.INFO, name + ": "
                            + (out == null ? "Millenaire's building block check not found; left as it is"
                            : "Millenaire's building block check reads an empty slot as a clash"));
                    return out;
                });
    }

    /** The class with the constructor's {@code getClass()} of the block it reads going through {@link #type}. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        for (MethodNode method : node.methods) {
            if (!method.name.equals("<init>")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions) {
                if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) insn).owner.equals("java/lang/Object")
                        && ((MethodInsnNode) insn).name.equals("getClass")) {
                    method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "type",
                            "(Ljava/lang/Object;)Ljava/lang/Class;", false));
                    ClassWriter writer = new ClassWriter(0);
                    node.accept(writer);
                    return writer.toByteArray();
                }
            }
        }
        return null;
    }

    /** The block's class; an empty slot's is {@code Void}, no block's class, so the check logs its clash. */
    public static Class<?> type(Object block) {
        return block == null ? Void.class : block.getClass();
    }
}
