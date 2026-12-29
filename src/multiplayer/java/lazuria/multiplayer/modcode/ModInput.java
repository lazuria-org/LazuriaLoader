package lazuria.multiplayer.modcode;

import lazuria.api.AdapterContext;
import lazuria.api.ClassTransform;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Mods' keyboard and mouse checks: a guest's act on the host asks for that guest's own (rule {@code guest.held-keys}),
 * and a guest's client tells of the wheel its screen reads.
 */
public final class ModInput {
    private ModInput() {
    }

    public static void register(AdapterContext context) {
        String rider = context.mappings().mapField("official", "sn", "aG", "Lsn;");
        String entity = context.mappings().mapDescriptor("official", "Lsn;");
        context.transforms().register("guest-input", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD, null,
                (name, bytes) -> mentions(bytes, "org/lwjgl/input/") ? PlayerTicks.rewrite(bytes, false, rider, entity) : null);
    }

    /** Only reuse a rider read from this very vehicle. A target or another entity's rider is unrelated. */
    static FieldInsnNode rider(MethodNode method, String owner, String field, String type) {
        if (field == null || method.name.startsWith("<") || (method.access & Opcodes.ACC_STATIC) != 0) {
            return null;
        }
        FieldInsnNode found = null;
        for (AbstractInsnNode i : method.instructions) {
            if (i.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) i).var == 0) {
                return null;
            }
            if (i.getOpcode() == Opcodes.GETFIELD && i.getPrevious() instanceof VarInsnNode
                    && i.getPrevious().getOpcode() == Opcodes.ALOAD && ((VarInsnNode) i.getPrevious()).var == 0) {
                FieldInsnNode f = (FieldInsnNode) i;
                if (f.owner.equals(owner) && f.name.equals(field) && f.desc.equals(type)) {
                    found = f;
                }
            }
        }
        return found;
    }

    private static boolean mentions(byte[] bytes, String text) {
        byte[] needle = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        outer:
        for (int i = 0; i + needle.length <= bytes.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (bytes[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
