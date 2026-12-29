package lazuria.mods.patches.craftingtable;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** The changes to the mod's classes for {@link CraftingTablePatch}. */
final class CraftingTableCode {
    static final String MENU = "ContainerCraftingTableII";
    static final String SLOT = "SlotCraftingTableII";
    static final String SCREEN = "GuiCraftingTableII";
    private static final String STORE = "inventory";
    private static final String ALL = "onRequestMaximumRecipeOutput";
    private static final String OWN = "lazuria$offers";
    private static final String SELF = "lazuria/mods/patches/craftingtable/CraftingTable";
    private static final int OFFERS = 40;
    private final String setItem;
    private final String takesItem;
    private final String remote;
    private final String tells;

    /**
     * The runtime names of a slot's {@code setItem} and what it takes, of whether a world is a network's, and of a
     * menu's telling who looks at it what changed.
     */
    CraftingTableCode(String setItem, String takesItem, String remote, String tells) {
        this.setItem = setItem;
        this.takesItem = takesItem;
        this.remote = remote;
        this.tells = tells;
    }

    /** The class changed, or null when it has not the shape known. */
    byte[] patch(String name, byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean done = name.endsWith(MENU) ? menu(node) : name.endsWith(SLOT) ? slot(node) : screen(node);
        if (!done) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private boolean menu(ClassNode node) {
        FieldInsnNode store = null;
        FieldInsnNode slots = null;
        FieldInsnNode world = null;
        FieldInsnNode isRemote = null;
        MethodNode start = null;
        MethodNode click = null;
        for (MethodNode method : node.methods) {
            start = method.name.equals("<init>") ? method : start;
            click = method.desc.startsWith("(IIZL") ? method : click;
        }
        if (start == null || click == null) {
            return false;
        }
        for (AbstractInsnNode insn : click.instructions) {
            if (insn instanceof FieldInsnNode) {
                FieldInsnNode field = (FieldInsnNode) insn;
                store = field.getOpcode() == Opcodes.GETSTATIC && field.name.equals(STORE) ? field : store;
                slots = field.desc.equals("Ljava/util/List;") ? field : slots;
                if (field.name.equals(remote) && field.desc.equals("Z") && field.getPrevious() instanceof FieldInsnNode) {
                    isRemote = field;
                    world = (FieldInsnNode) field.getPrevious();
                }
            }
        }
        AbstractInsnNode begun = null; // the parent's constructor
        for (AbstractInsnNode insn : start.instructions) {
            begun = begun == null && insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals(
                    node.superName) ? insn : begun;
        }
        if (store == null || slots == null || isRemote == null || begun == null) {
            return false;
        }
        String type = store.desc.substring(1, store.desc.length() - 1);
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) == 0) {
                for (AbstractInsnNode insn : method.instructions.toArray()) {
                    if (insn.getOpcode() == Opcodes.GETSTATIC && ((FieldInsnNode) insn).name.equals(STORE)) {
                        method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                        method.instructions.set(insn, new FieldInsnNode(Opcodes.GETFIELD, node.name, OWN, store.desc));
                    }
                }
            }
        }
        node.visitField(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, OWN, store.desc, null, null).visitEnd();
        InsnList made = new InsnList();
        made.add(new VarInsnNode(Opcodes.ALOAD, 0));
        made.add(new TypeInsnNode(Opcodes.NEW, type));
        made.add(new InsnNode(Opcodes.DUP));
        made.add(new LdcInsnNode("offers"));
        made.add(new IntInsnNode(Opcodes.BIPUSH, OFFERS));
        made.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, type, "<init>", "(Ljava/lang/String;I)V", false));
        made.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, OWN, store.desc));
        start.instructions.insert(begun, made);
        InsnList asks = new InsnList(); // CraftingTable.click(this, slots, slot, player, remote) before all else
        asks.add(new VarInsnNode(Opcodes.ALOAD, 0));
        asks.add(new VarInsnNode(Opcodes.ALOAD, 0));
        asks.add(new FieldInsnNode(Opcodes.GETFIELD, slots.owner, slots.name, slots.desc));
        asks.add(new VarInsnNode(Opcodes.ILOAD, 1));
        asks.add(new VarInsnNode(Opcodes.ALOAD, 4));
        asks.add(new VarInsnNode(Opcodes.ALOAD, 0));
        asks.add(new FieldInsnNode(Opcodes.GETFIELD, world.owner, world.name, world.desc));
        asks.add(new FieldInsnNode(Opcodes.GETFIELD, isRemote.owner, isRemote.name, isRemote.desc));
        asks.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "click",
                "(Ljava/lang/Object;Ljava/util/List;ILjava/lang/Object;Z)V", false));
        thrownByTheGuest(click, isRemote);
        click.instructions.insert(asks);
        node.methods.stream().filter(method -> method.name.equals(ALL)).forEach(method -> toldAtItsEnd(node, method));
        return true;
    }

    /**
     * A click outside the window throws what the cursor holds. The mod leaves a guest's clicks to its server, which
     * answers with what it gave; here it gives nothing, and the guest went on seeing the stack on its cursor. As in any
     * other menu, the guest's client throws it too.
     */
    private static void thrownByTheGuest(MethodNode click, FieldInsnNode isRemote) {
        InsnList leaves = new InsnList();
        leaves.add(new VarInsnNode(Opcodes.ILOAD, 1));
        leaves.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "leaves", "(ZI)Z", false));
        click.instructions.insert(isRemote, leaves);
    }

    /**
     * As many as can be made: the mod's menu tells what changed as it takes the things for each, and then lays the thing
     * made in the bag. The last one stayed untold, and a guest saw one less than it had.
     */
    private void toldAtItsEnd(ClassNode node, MethodNode method) {
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn.getOpcode() == Opcodes.RETURN) {
                method.instructions.insertBefore(insn, new VarInsnNode(Opcodes.ALOAD, 0));
                method.instructions.insertBefore(insn, new MethodInsnNode(Opcodes.INVOKEVIRTUAL, node.superName, tells,
                        "()V", false));
            }
        }
    }

    /** {@code setItem(stack) { if (player.world.remote) CraftingTable.stale(); else super.setItem(stack); }} */
    private boolean slot(ClassNode node) {
        FieldInsnNode player = null;
        FieldInsnNode world = null;
        for (MethodNode method : node.methods) {
            if (method.name.equals(setItem) && method.desc.equals(takesItem)) {
                return false;
            }
            for (AbstractInsnNode insn : method.instructions) {
                AbstractInsnNode next = insn.getNext();
                if (world == null && insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).owner.equals(node.name)
                        && next != null && next.getOpcode() == Opcodes.GETFIELD) {
                    player = (FieldInsnNode) insn;
                    world = (FieldInsnNode) next;
                }
            }
        }
        if (world == null) {
            return false;
        }
        MethodVisitor m = node.visitMethod(Opcodes.ACC_PUBLIC, setItem, takesItem, null, null);
        Label hosts = new Label();
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitFieldInsn(Opcodes.GETFIELD, player.owner, player.name, player.desc);
        m.visitFieldInsn(Opcodes.GETFIELD, world.owner, world.name, world.desc);
        m.visitFieldInsn(Opcodes.GETFIELD, world.desc.substring(1, world.desc.length() - 1), remote, "Z");
        m.visitJumpInsn(Opcodes.IFEQ, hosts);
        m.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, "stale", "()V", false);
        m.visitInsn(Opcodes.RETURN);
        m.visitLabel(hosts);
        m.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, node.superName, setItem, takesItem, false);
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        return true;
    }

    /** {@code CraftingTable.drawn(menu, rolled)} before each frame of the screen. */
    private static boolean screen(ClassNode node) {
        for (MethodNode method : node.methods) {
            if (!method.desc.equals("(IIF)V")) {
                continue;
            }
            FieldInsnNode menu = null;
            FieldInsnNode rolled = null;
            for (AbstractInsnNode insn : method.instructions) {
                AbstractInsnNode next = insn.getNext();
                if (insn.getOpcode() == Opcodes.GETFIELD && next != null && next.getOpcode() == Opcodes.CHECKCAST
                        && ((TypeInsnNode) next).desc.equals(MENU)) {
                    menu = (FieldInsnNode) insn;
                }
                rolled = insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).desc.equals("F") ? (FieldInsnNode) insn : rolled;
            }
            if (menu != null && rolled != null) {
                InsnList before = new InsnList();
                before.add(new VarInsnNode(Opcodes.ALOAD, 0));
                before.add(new FieldInsnNode(Opcodes.GETFIELD, menu.owner, menu.name, menu.desc));
                before.add(new VarInsnNode(Opcodes.ALOAD, 0));
                before.add(new FieldInsnNode(Opcodes.GETFIELD, rolled.owner, rolled.name, rolled.desc));
                before.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "drawn", "(Ljava/lang/Object;F)V", false));
                method.instructions.insert(before);
                return true;
            }
        }
        return false;
    }
}
