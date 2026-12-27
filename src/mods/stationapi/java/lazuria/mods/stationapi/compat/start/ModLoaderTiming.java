package lazuria.mods.stationapi.compat.start;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The game's start ({@code Minecraft.init}), with ModLoader started where StationAPI's registries are
 * still open. ModLoader starts itself at the first of its hooks the game reaches, the entity render
 * dispatcher's creation; StationAPI freezes its registries a few steps before, when the texture
 * manager is set, and a stat, block or item made after that cannot be registered. A {@code PATCH}
 * (after Mixin, so StationAPI's callback is already there) starts ModLoader right after the texture
 * manager is set, ahead of that callback ({@link ModLoaderEarly#start}), and sets ModLoader's game
 * renderer again after the game makes its own ({@link ModLoaderEarly#keepRenderer}).
 */
public final class ModLoaderTiming {
    public static final String MINECRAFT = "net/minecraft/client/Minecraft";
    private static final String START = "m_81815981";
    private static final String TEXTURES = "f_45465196";
    public static final String RENDERER = "f_19113424";
    private static final String EARLY = ModLoaderEarly.class.getName().replace('.', '/');

    private ModLoaderTiming() {
    }

    /** The patched class, or null when its start has neither field store. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int calls = 0;
        for (MethodNode method : node.methods) {
            if (!method.name.equals(START) || !method.desc.equals("()V")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.PUTFIELD || !((FieldInsnNode) insn).owner.equals(MINECRAFT)) {
                    continue;
                }
                String field = ((FieldInsnNode) insn).name;
                if (field.equals(TEXTURES) || field.equals(RENDERER)) {
                    InsnList call = new InsnList();
                    call.add(new VarInsnNode(Opcodes.ALOAD, 0));
                    call.add(new MethodInsnNode(Opcodes.INVOKESTATIC, EARLY, field.equals(TEXTURES) ? "start"
                            : "keepRenderer", "(Ljava/lang/Object;)V", false));
                    method.instructions.insert(insn, call);
                    calls++;
                }
            }
        }
        if (calls != 2) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }
}
