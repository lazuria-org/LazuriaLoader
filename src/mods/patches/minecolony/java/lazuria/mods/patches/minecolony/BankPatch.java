package lazuria.mods.patches.minecolony;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import lazuria.mods.patches.HostedMod;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * MineColony's bank shows a guest what it gives. On a client it leaves the reckoning to the host, but the places of what
 * it gives take nothing that is laid in them, the host's word too, and its save data, which a guest gets as it changes, has
 * only what was laid in: a guest saw six empty places. What the host says of them now goes to the store itself, and stays
 * there when the save data comes. As its player takes a coin the client reckons too, as single player does: the host's
 * places are as they were by then, and nothing is told of them.
 */
public final class BankPatch extends HostedMod implements Opcodes {
    private static final String SHA = "dfc964a181ffaa3ae5d5b850980fa944ae9d428b6ab3b0cd80fd8d809628ceaa";
    private static final String MENU = "CraftingInventoryChangerCB";
    private static final String STORE = "TileEntityChanger";
    private static final String STACKS = "changerItemStacks";
    private static final String SELF = "lazuria/mods/patches/minecolony/BankPatch";
    /** The first place of what it gives; the menu has every place one before. */
    private static final int GIVES = 7;
    private static volatile String set;
    private static volatile String world;
    private static volatile String remote;

    /** The runtime names of an inventory's {@code setItem}, a block entity's world and whether that is a network's. */
    static void names(String setItem, String ofWorld, String isRemote) {
        set = setItem;
        world = ofWorld;
        remote = isRemote;
    }

    @Override
    public String id() {
        return "mod-patch.colony-bank";
    }

    @Override
    public void configure(AdapterContext context) {
        Mappings names = context.mappings();
        names(names.mapMethod("official", "lw", "a", "(ILiz;)V"), names.mapField("official", "ow", "d", "Lfd;"),
                names.mapField("official", "fd", "B", "Z"));
        inWorld(context, SHA, 1, node -> node.name.equals(MENU) ? menu(node, names)
                : store(node, names), MENU, STORE);
    }

    /** What the host says of a place, or of all, goes to the store before the menu's slots see it. */
    static boolean menu(ClassNode node, Mappings names) {
        String store = null;
        for (AbstractInsnNode insn : node.methods.stream().filter(m -> m.name.equals("<init>")).findFirst()
                .map(m -> m.instructions.toArray()).orElse(new AbstractInsnNode[0])) {
            store = insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).name.equals("changerInventory")
                    ? ((FieldInsnNode) insn).desc : store;
        }
        String one = names.mapMethod("official", "dw", "a", "(ILiz;)V");
        String all = names.mapMethod("official", "dw", "a", "([Liz;)V");
        String ofOne = names.mapDescriptor("official", "(ILiz;)V");
        String ofAll = names.mapDescriptor("official", "([Liz;)V");
        for (MethodNode method : node.methods) {
            if (method.name.equals(one) && method.desc.equals(ofOne) || method.name.equals(all) && method.desc.equals(ofAll)) {
                return false;
            }
        }
        if (store == null) {
            return false;
        }
        MethodNode told = new MethodNode(ACC_PUBLIC, one, ofOne, null, null);
        told.visitVarInsn(ALOAD, 0);
        told.visitFieldInsn(GETFIELD, node.name, "changerInventory", store);
        told.visitVarInsn(ILOAD, 1);
        told.visitVarInsn(ALOAD, 2);
        told.visitMethodInsn(INVOKESTATIC, SELF, "told", "(Ljava/lang/Object;ILjava/lang/Object;)V", false);
        told.visitVarInsn(ALOAD, 0);
        told.visitVarInsn(ILOAD, 1);
        told.visitVarInsn(ALOAD, 2);
        told.visitMethodInsn(INVOKESPECIAL, node.superName, one, ofOne, false);
        told.visitInsn(RETURN);
        node.methods.add(told);
        MethodNode every = new MethodNode(ACC_PUBLIC, all, ofAll, null, null);
        every.visitVarInsn(ALOAD, 0);
        every.visitFieldInsn(GETFIELD, node.name, "changerInventory", store);
        every.visitVarInsn(ALOAD, 1);
        every.visitMethodInsn(INVOKESTATIC, SELF, "told", "(Ljava/lang/Object;[Ljava/lang/Object;)V", false);
        every.visitVarInsn(ALOAD, 0);
        every.visitVarInsn(ALOAD, 1);
        every.visitMethodInsn(INVOKESPECIAL, node.superName, all, ofAll, false);
        every.visitInsn(RETURN);
        node.methods.add(every);
        return true;
    }

    /** The store keeps what it gives as it reads its save data, and reckons in a guest's world as in any. */
    static boolean store(ClassNode node, Mappings names) {
        int changed = 0;
        int reckons = 0;
        String network = names.mapField("official", "fd", "B", "Z");
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.name.equals("<init>") ? new AbstractInsnNode[0] : method.instructions.toArray()) {
                if (insn.getOpcode() == PUTFIELD && ((FieldInsnNode) insn).name.equals(STACKS)) {
                    InsnList keep = new InsnList();
                    keep.add(new InsnNode(DUP2));
                    keep.add(new MethodInsnNode(INVOKESTATIC, SELF, "keep", "(Ljava/lang/Object;Ljava/lang/Object;)V", false));
                    method.instructions.insertBefore(insn, keep);
                    changed++;
                } else if (insn.getOpcode() == GETFIELD && ((FieldInsnNode) insn).name.equals(network)
                        && ((FieldInsnNode) insn).desc.equals("Z") && insn.getNext().getOpcode() == IFNE) {
                    method.instructions.insertBefore(insn, new InsnNode(POP));
                    method.instructions.set(insn, new InsnNode(ICONST_0));
                    reckons++;
                }
            }
        }
        return changed == 1 && reckons == 1;
    }

    /** The host's word for one place of the menu. */
    public static void told(Object store, int slot, Object stack) {
        if (slot + 1 < GIVES) {
            return;
        }
        try {
            if (slot + 1 < Array.getLength(stacks(store).get(store)) && guest(store)) {
                for (Method method : store.getClass().getMethods()) {
                    if (method.getName().equals(set) && method.getParameterTypes().length == 2
                            && method.getReturnType() == void.class && method.getParameterTypes()[0] == int.class
                            && !method.getParameterTypes()[1].isPrimitive()) {
                        method.invoke(store, slot + 1, stack);
                        return;
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("MineColony's bank", error);
        }
    }

    /** The host's word for all places of the menu. */
    public static void told(Object store, Object[] stacks) {
        for (int slot = 0; slot < stacks.length; slot++) {
            told(store, slot, stacks[slot]);
        }
    }

    /** What a guest's store gives goes over into the places its save data is read into. */
    public static void keep(Object store, Object read) {
        try {
            Object before = stacks(store).get(store);
            for (int i = GIVES; before != null && guest(store) && i < Math.min(Array.getLength(before), Array.getLength(read)); i++) {
                Array.set(read, i, Array.get(before, i));
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("MineColony's bank", error);
        }
    }

    private static Field stacks(Object store) throws NoSuchFieldException {
        Field field = store.getClass().getDeclaredField(STACKS);
        field.setAccessible(true);
        return field;
    }

    private static boolean guest(Object store) throws ReflectiveOperationException {
        Object of = store.getClass().getField(world).get(store);
        return of != null && of.getClass().getField(remote).getBoolean(of);
    }
}
