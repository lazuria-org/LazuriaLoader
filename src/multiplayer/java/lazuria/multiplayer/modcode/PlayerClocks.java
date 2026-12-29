package lazuria.multiplayer.modcode;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.api.AdapterContext;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A periodic job on one player counts that player's calls (rule {@code mods.player-clock}).
 * Counting everybody's calls together can give every sixteenth turn to the same player.
 */
public final class PlayerClocks {
    private static final Map<Object, Map<String, Integer>> TURNS = new WeakHashMap<>();

    private PlayerClocks() {
    }

    public static synchronized int next(Object player, String clock) {
        return TURNS.computeIfAbsent(player, p -> new HashMap<>()).merge(clock, 1, Integer::sum);
    }

    public static void register(AdapterContext context) {
        String player = context.mappings().mapDescriptor("official", "(Lgs;)V");
        NetworkWorldTest.register(context, "player-clocks", (name, bytes) -> rewrite(bytes, player), player);
    }

    /** Keep the field and the mod's tests of it. Only the increment at entry changes. */
    static byte[] rewrite(byte[] bytes, String player) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if ((method.access & Opcodes.ACC_STATIC) == 0 || !method.desc.equals(player)) {
                continue;
            }
            InsnList code = method.instructions;
            AbstractInsnNode first = code.getFirst();
            while (first != null && first.getOpcode() < 0) {
                first = first.getNext();
            }
            if (first == null || first.getOpcode() != Opcodes.GETSTATIC) {
                continue;
            }
            FieldInsnNode counter = (FieldInsnNode) first;
            if (!counter.owner.equals(node.name) || !counter.desc.equals("I")
                    || !followed(first, Opcodes.ICONST_1, Opcodes.IADD, Opcodes.PUTSTATIC)
                    || !periodic(node, method, counter)) {
                continue;
            }
            InsnList turn = new InsnList();
            turn.add(new VarInsnNode(Opcodes.ALOAD, 0));
            turn.add(new LdcInsnNode(node.name + "." + counter.name));
            turn.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "lazuria/multiplayer/modcode/PlayerClocks", "next",
                    "(Ljava/lang/Object;Ljava/lang/String;)I", false));
            code.insertBefore(first, turn);
            code.remove(first.getNext());
            code.remove(first.getNext());
            code.remove(first);
            changed = true;
        }
        if (!changed) {
            return null;
        }
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** A zero-based clock, advanced here alone, read only for periodic tests in this method. */
    private static boolean periodic(ClassNode node, MethodNode job, FieldInsnNode counter) {
        AbstractInsnNode write = counter.getNext().getNext().getNext();
        boolean increment = false;
        boolean gate = false;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode i : method.instructions) {
                if (!(i instanceof FieldInsnNode)) {
                    continue;
                }
                FieldInsnNode field = (FieldInsnNode) i;
                if (!field.owner.equals(node.name) || !field.name.equals(counter.name)) {
                    continue;
                }
                if (i == write) {
                    increment = true;
                } else if (method.name.equals("<clinit>") && i.getOpcode() == Opcodes.PUTSTATIC
                        && i.getPrevious() != null && i.getPrevious().getOpcode() == Opcodes.ICONST_0) {
                    continue;
                } else if (i != counter) {
                    if (method != job || i.getOpcode() != Opcodes.GETSTATIC
                            || !followed(i, Opcodes.BIPUSH, Opcodes.IREM, Opcodes.IFNE)) {
                        return false;
                    }
                    gate = true;
                }
            }
        }
        return increment && gate;
    }

    private static boolean followed(AbstractInsnNode i, int... ops) {
        for (int op : ops) {
            i = i.getNext();
            if (i == null || i.getOpcode() != op) {
                return false;
            }
        }
        return true;
    }
}
