package lazuria.mods.stationapi.compat.start;

import java.io.File;
import lazuria.mods.stationapi.compat.shape.ClassShape;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Rule {@code resources.missing-sounds} (docs/resolver/screen.md, "Sounds"): the sound manager takes no file that is
 * not there. The game's download thread fetches what the index names and then hands it over. A classic pack's copy of the
 * thread fetches nothing, which is the same on its own, where the index is gone; beside a StationAPI pack a mod
 * answers for the index, and the copy handed over names without files. The game's sound library reads such a file for
 * ever while it holds its lock, so the first sound of that name stopped the game for good.
 */
public final class MissingSounds {
    /** The game's sound manager (Feather {@code SoundManager}, official {@code ij}). */
    public static final String MANAGER = "net/minecraft/unmapped/C_03111506";
    private static final String TAKES = "(Ljava/lang/String;Ljava/io/File;)V";
    private static int missing;

    private MissingSounds() {
    }

    /** The manager asking for the file before it takes a sound, a record or a piece of music. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!method.desc.equals(TAKES) || !method.name.startsWith("m_")
                    || (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) != 0) {
                continue;
            }
            InsnList head = new InsnList();
            LabelNode there = new LabelNode();
            head.add(new VarInsnNode(Opcodes.ALOAD, 1));
            head.add(new VarInsnNode(Opcodes.ALOAD, 2));
            head.add(new MethodInsnNode(Opcodes.INVOKESTATIC, MissingSounds.class.getName().replace('.', '/'),
                    "soundThere", "(Ljava/lang/String;Ljava/io/File;)Z", false));
            head.add(new JumpInsnNode(Opcodes.IFNE, there));
            head.add(new InsnNode(Opcodes.RETURN));
            head.add(there);
            ClassShape.frame(node, head, new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
            method.instructions.insert(head);
            changed = true;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return changed ? writer.toByteArray() : null;
    }

    /** Whether the sound's file is there; the first that is not is named in the log. */
    public static boolean soundThere(String name, File file) {
        if (file == null || file.isFile()) {
            return true;
        }
        if (missing++ == 0) {
            System.out.println("[lazuria-loader] resources.missing-sounds: no file for " + name + " (" + file
                    + "); it stays silent, as do others without one");
        }
        return false;
    }
}
