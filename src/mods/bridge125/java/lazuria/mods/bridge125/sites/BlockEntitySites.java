package lazuria.mods.bridge125.sites;

import java.util.Collections;
import java.util.Set;
import lazuria.api.ClassTransform;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.translate.Era125Members;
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
 * {@code getBlockEntityAt} makes none where the block answers false for its metadata. The world's and the
 * chunk's own calls of {@code setBlockEntityAt} go through {@code BlockEntities.setAt}, which places such a
 * block entity itself in a chunk of another class (StationAPI's flattened chunk tests Beta's has-block-entity
 * table, where Railcraft's tracks are absent). And a block entity the world is given while others tick stands in its
 * chunk at once for a 1.2.5 block or from a 1.2.5 mod ({@code BlockEntities.placedInTick}), as Forge's world puts it there, where Beta's
 * waits for the end of the tick, and the tick's end clears only a removed one ({@code BlockEntities.cleaned}, Forge's
 * {@code cleanChunkBlockTileEntity}), where Beta clears whatever stands at its place: RedPower's frames landed one by one, each telling the next, and a landed frame
 * asked meanwhile had no block entity and removed itself. One the world is told to take away while others tick leaves its
 * chunk at once too when it is a 1.2.5 mod's ({@code BlockEntities.removedInTick}).
 */
public final class BlockEntitySites implements ClassTransform {
    private static final String U = "net/minecraft/unmapped/";
    private static final String CHUNK = U + "C_14917579";
    private final String chunk;
    private final String world;
    private final String setName;
    private final String setDesc;
    private final String set;
    private final String get;
    private final String give;
    private final String remove;
    private final String taken;
    private final String[] told;

    public BlockEntitySites(Mappings m) {
        chunk = m.mapClass("intermediary", CHUNK);
        String entity = "L" + U + "C_40735137;";
        world = m.mapClass("intermediary", U + "C_64041439");
        setName = m.mapMethod("intermediary", CHUNK, "m_74010736", "(III" + entity + ")V");
        setDesc = m.mapDescriptor("intermediary", "(III" + entity + ")V");
        set = setName + setDesc;
        remove = m.mapMethod("intermediary", CHUNK, "m_89713558", "(III)V");
        give = m.mapMethod("intermediary", U + "C_64041439", "m_50369088", "(III" + entity + ")V") + setDesc;
        taken = m.mapMethod("intermediary", U + "C_64041439", "m_99668886", "(III)V") + "(III)V";
        told = new String[] {m.mapClass("intermediary", U + "C_40735137"),
            m.mapMethod("intermediary", U + "C_40735137", "m_43941529", "()V")};
        get = m.mapMethod("intermediary", CHUNK, "m_88099179", "(III)" + entity)
                + m.mapDescriptor("intermediary", "(III)" + entity);
    }

    public Set<String> targets() {
        return new java.util.HashSet<>(java.util.Arrays.asList(chunk, world));
    }

    @Override
    public byte[] transform(String name, byte[] bytes) {
        ClassNode type = new ClassNode();
        new ClassReader(bytes).accept(type, 0);
        for (MethodNode method : type.methods) {
            String key = method.name + method.desc;
            if (name.equals(chunk) && key.equals(set)) {
                setting(method);
            } else if (name.equals(chunk) && key.equals(get)) {
                getting(method);
            } else if (name.equals(world) && key.equals(give)) {
                giving(method);
            } else if (name.equals(world) && key.equals(taken)) {
                taking(method);
            } else if (name.equals(world) && method.desc.equals("()V")) {
                cleaning(method);
            }
            calls(method);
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

    /** A call of the chunk's {@code setBlockEntityAt}: {@code BlockEntities.setAt(chunk, x, y, z, entity)}. */
    private void calls(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && insn.getOpcode() == Opcodes.INVOKEVIRTUAL
                    && ((MethodInsnNode) insn).owner.equals(chunk) && ((MethodInsnNode) insn).name.equals(setName)
                    && ((MethodInsnNode) insn).desc.equals(setDesc)) {
                String entity = setDesc.substring(setDesc.indexOf("III") + 3, setDesc.indexOf(')'));
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                        Era125Members.HELPERS + "BlockEntities", "setAt", "(L" + chunk + ";III" + entity + ")V", false));
            }
        }
    }

    /** The world's {@code pendingBlockEntities.add(entity)}, the first of its two adds, is told to the bridge. */
    private void giving(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.INVOKEINTERFACE && ((MethodInsnNode) insn).name.equals("add")) {
                InsnList told = new InsnList();
                AbstractInsnNode list = insn;
                while (!(list instanceof FieldInsnNode) || !((FieldInsnNode) list).desc.equals("Ljava/util/List;")) {
                    list = list.getPrevious();
                }
                told.add(new VarInsnNode(Opcodes.ALOAD, 0));
                told.add(new VarInsnNode(Opcodes.ALOAD, 0));
                told.add(list.clone(java.util.Collections.emptyMap()));
                for (int local = 1; local <= 3; local++) {
                    told.add(new VarInsnNode(Opcodes.ILOAD, local));
                }
                told.add(new VarInsnNode(Opcodes.ALOAD, 4));
                String entity = setDesc.substring(setDesc.indexOf("III") + 3, setDesc.indexOf(')'));
                told.add(new MethodInsnNode(Opcodes.INVOKESTATIC, Era125Members.HELPERS + "BlockEntities",
                        "placedInTick", "(L" + world + ";Ljava/util/List;III" + entity + ")V", false));
                method.instructions.insertBefore(insn.getNext().getNext(), told); // past the add's answer, dropped
                return;
            }
        }
    }

    /** The world's word to one it takes away while others tick: {@code BlockEntities.removedInTick(entity, world, x, y, z)}. */
    private void taking(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(told[0])
                    && ((MethodInsnNode) insn).name.equals(told[1]) && ((MethodInsnNode) insn).desc.equals("()V")) {
                method.instructions.insertBefore(insn, place("removedInTick", "(L" + told[0] + ";L" + world + ";III)V"));
                method.instructions.remove(insn);
            }
        }
    }

    /** The tick's clearing of a removed block entity's place: {@code BlockEntities.cleaned(chunk, x, y, z)}. */
    private void cleaning(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(chunk)
                    && ((MethodInsnNode) insn).name.equals(remove) && ((MethodInsnNode) insn).desc.equals("(III)V")) {
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                        Era125Members.HELPERS + "BlockEntities", "cleaned", "(L" + chunk + ";III)V", false));
            }
        }
    }

    private void getting(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.BALOAD && insn.getPrevious().getPrevious() instanceof FieldInsnNode) {
                method.instructions.insert(insn, place("has", "(ZL" + chunk + ";III)Z"));
            }
        }
    }
}
