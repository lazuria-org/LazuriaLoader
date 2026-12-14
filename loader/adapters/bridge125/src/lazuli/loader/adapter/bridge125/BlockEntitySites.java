package lazuli.loader.adapter.bridge125;

import java.util.Collections;
import java.util.Set;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge 1.2.5's {@code hasTileEntity(metadata)} in Beta's chunk, as a {@code PATCH} registered only while
 * 1.2.5 mods are installed: {@code setBlockEntityAt} takes a block entity where the block holds one
 * ({@code api/era/BlockEntities.holds}: a mod block of any class that answers true, Railcraft's tracks) and
 * takes no {@code null} one (a mod block whose {@code getBlockEntity(metadata)} makes none), and
 * {@code getBlockEntityAt} makes none where the block answers false for its metadata.
 */
final class BlockEntitySites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String CHUNK = U + "C_14917579";
    private final String chunk;
    private final String set;
    private final String get;

    BlockEntitySites(Mappings m) {
        chunk = m.mapClass("intermediary", CHUNK);
        String entity = "L" + U + "C_40735137;";
        set = m.mapMethod("intermediary", CHUNK, "m_74010736", "(III" + entity + ")V")
                + m.mapDescriptor("intermediary", "(III" + entity + ")V");
        get = m.mapMethod("intermediary", CHUNK, "m_88099179", "(III)" + entity)
                + m.mapDescriptor("intermediary", "(III)" + entity);
    }

    Set<String> targets() {
        return Collections.singleton(chunk);
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        for (MethodNode method : type.methods) {
            String key = method.name + method.desc;
            if (key.equals(set)) {
                setting(method);
            } else if (key.equals(get)) {
                getting(method);
            }
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        type.accept(writer);
        return writer.toByteArray();
    }

    private InsnList place(String helper, String desc) {
        InsnList place = new InsnList();
        place.add(new VarInsnNode(Opcodes.ALOAD, 0));
        for (int local = 1; local <= 3; local++) {
            place.add(new VarInsnNode(Opcodes.ILOAD, local));
        }
        place.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "BlockEntities", helper, desc,
                false));
        return place;
    }

    private void setting(MethodNode method) {
        InsnList head = new InsnList();
        LabelNode given = new LabelNode();
        head.add(new VarInsnNode(Opcodes.ALOAD, 4));
        head.add(new JumpInsnNode(Opcodes.IFNONNULL, given));
        head.add(new InsnNode(Opcodes.RETURN));
        head.add(given);
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INSTANCEOF) {
                method.instructions.insertBefore(insn, place("holds", "(Ljava/lang/Object;L" + chunk + ";III)Z"));
                method.instructions.remove(insn);
            }
        }
        method.instructions.insert(head);
    }

    private void getting(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.BALOAD && insn.getPrevious().getPrevious() instanceof FieldInsnNode) {
                method.instructions.insert(insn, place("has", "(ZL" + chunk + ";III)Z"));
            }
        }
    }
}
