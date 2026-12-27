package lazuria.mods.stationapi.compat.shape;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge's tessellator, given back the two members StationAPI's renderer reaches: the buffer size
 * field and the constructor that takes it. Forge replaced the fixed buffer with one that grows
 * ({@code rawBufferSize}, set free after a large draw) and the constructor with a no-argument one.
 * Here Forge's size field takes the game's field name, so StationAPI's accessor reads and grows the
 * buffer Forge grows; the constructor taking a size allocates that buffer; and the buffer is
 * allocated again (Forge's first size, 65,536 ints) wherever Forge drops it, since StationAPI writes
 * a quad into the buffer before it checks the room left.
 */
public final class ForgeTessellator {
    /** The tessellator (Feather {@code Tessellator}) in intermediary names. */
    public static final String CLASS = "net/minecraft/unmapped/C_96603444";
    private static final String SIZE = "f_30381173";
    private static final String BUFFER = "f_96386002";
    private static final String FORGE_SIZE = "rawBufferSize";
    private static final int FIRST_SIZE = 0x10000;
    private static final String STATIC = "$static";

    private ForgeTessellator() {
    }

    /**
     * Whether the class is Forge's tessellator: a grown buffer's size and no game size field, or one the copy made
     * static (a shaders copy keeps a native size there).
     */
    public static boolean applies(ClassNode node) {
        FieldNode size = field(node, SIZE);
        return node.name.equals(CLASS) && field(node, FORGE_SIZE) != null
                && (size == null || (size.access & Opcodes.ACC_STATIC) != 0);
    }

    public static void patch(ClassNode node) {
        FieldNode taken = field(node, SIZE);
        if (taken != null) {
            taken.name = SIZE + STATIC;
        }
        field(node, FORGE_SIZE).name = SIZE;
        for (MethodNode method : node.methods) {
            boolean dropsBuffer = false;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof FieldInsnNode && ((FieldInsnNode) insn).owner.equals(CLASS)) {
                    FieldInsnNode field = (FieldInsnNode) insn;
                    boolean statics = field.getOpcode() == Opcodes.GETSTATIC || field.getOpcode() == Opcodes.PUTSTATIC;
                    field.name = field.name.equals(SIZE) && statics ? SIZE + STATIC
                            : field.name.equals(FORGE_SIZE) ? SIZE : field.name;
                    dropsBuffer |= field.getOpcode() == Opcodes.PUTFIELD && field.name.equals(BUFFER)
                            && insn.getPrevious().getOpcode() == Opcodes.ACONST_NULL;
                }
            }
            if (dropsBuffer) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() == Opcodes.RETURN) {
                        method.instructions.insertBefore(insn, allocateIfDropped());
                    }
                }
            }
        }
        node.methods.add(sizedConstructor());
    }

    /** {@code if (buffer == null) { size = 65536; buffer = new int[size]; }} */
    private static InsnList allocateIfDropped() {
        InsnList out = new InsnList();
        LabelNode kept = new LabelNode();
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(new FieldInsnNode(Opcodes.GETFIELD, CLASS, BUFFER, "[I"));
        out.add(new JumpInsnNode(Opcodes.IFNONNULL, kept));
        out.add(allocate(new LdcInsnNode(FIRST_SIZE)));
        out.add(kept);
        return out;
    }

    /** {@code Tessellator(int size) { this(); this.size = size; buffer = new int[size]; }} */
    private static MethodNode sizedConstructor() {
        MethodNode method = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "(I)V", null, null);
        method.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        method.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, CLASS, "<init>", "()V", false));
        method.instructions.add(allocate(new VarInsnNode(Opcodes.ILOAD, 1)));
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        method.maxStack = 3;
        method.maxLocals = 2;
        return method;
    }

    /** {@code size = <n>; buffer = new int[size];} */
    private static InsnList allocate(AbstractInsnNode size) {
        InsnList out = new InsnList();
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(size);
        out.add(new FieldInsnNode(Opcodes.PUTFIELD, CLASS, SIZE, "I"));
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(new VarInsnNode(Opcodes.ALOAD, 0));
        out.add(new FieldInsnNode(Opcodes.GETFIELD, CLASS, SIZE, "I"));
        out.add(new IntInsnNode(Opcodes.NEWARRAY, Opcodes.T_INT));
        out.add(new FieldInsnNode(Opcodes.PUTFIELD, CLASS, BUFFER, "[I"));
        return out;
    }

    private static FieldNode field(ClassNode node, String name) {
        for (FieldNode field : node.fields) {
            if (field.name.equals(name)) {
                return field;
            }
        }
        return null;
    }
}
