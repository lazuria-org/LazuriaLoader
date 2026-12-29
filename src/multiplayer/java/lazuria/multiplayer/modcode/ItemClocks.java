package lazuria.multiplayer.modcode;

import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.core.WeakIdentities;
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

/** All stacks of an item share one item object. Its periodic work for a player cannot share one clock. */
public final class ItemClocks {
    private static final String SELF = "lazuria/multiplayer/modcode/ItemClocks";
    private static final WeakIdentities<Object, WeakIdentities<Object, Map<String, Integer>>> COUNTS =
            new WeakIdentities<>();

    private ItemClocks() {
    }

    private static Map<String, Integer> counts(Object item, Object player) {
        return COUNTS.getOrCreate(player, WeakIdentities::new).getOrCreate(item, java.util.HashMap::new);
    }

    public static synchronized int get(Object item, Object player, String name) {
        return counts(item, player).getOrDefault(name, 0);
    }

    public static synchronized void put(Object item, int count, Object player, String name) {
        counts(item, player).put(name, count);
    }

    public static void register(AdapterContext context) {
        String job = context.mappings().mapDescriptor("official", "(Liz;Lfd;Lgs;)V");
        NetworkWorldTest.register(context, "item-clocks", (name, bytes) -> rewrite(bytes, job), job);
    }

    static byte[] rewrite(byte[] bytes, String job) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0 || !m.desc.equals(job) || m.name.startsWith("<")) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions.toArray()) {
                if (i.getOpcode() == Opcodes.GETFIELD && i.getPrevious() != null && i.getPrevious().getOpcode() == Opcodes.DUP
                        && PlayerClocks.followed(i, Opcodes.ICONST_1, Opcodes.IADD, Opcodes.PUTFIELD)) {
                    FieldInsnNode f = (FieldInsnNode) i;
                    if (f.owner.equals(node.name) && f.desc.equals("I") && periodic(node, m, f)) {
                        split(m, f);
                        changed = true;
                    }
                }
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        return out.toByteArray();
    }

    /** No external use in this class, no other writes except zero initialization and a reset to one. */
    private static boolean periodic(ClassNode node, MethodNode job, FieldInsnNode clock) {
        boolean gate = false;
        AbstractInsnNode increment = clock.getNext().getNext().getNext();
        if (!same(increment, clock)) {
            return false;
        }
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode i : m.instructions) {
                if (m == job && i.getOpcode() == Opcodes.ASTORE && ((VarInsnNode) i).var == 3) {
                    return false;
                }
                if (!same(i, clock) || i == clock || i == increment) {
                    continue;
                }
                if (i.getOpcode() == Opcodes.PUTFIELD && i.getPrevious() != null) {
                    int value = i.getPrevious().getOpcode();
                    if (m.name.equals("<init>") && value == Opcodes.ICONST_0 || m == job && value == Opcodes.ICONST_1) {
                        continue;
                    }
                }
                if (m != job || i.getOpcode() != Opcodes.GETFIELD) {
                    return false;
                }
                if (PlayerClocks.followed(i, Opcodes.BIPUSH, Opcodes.IREM, Opcodes.IFNE)) {
                    gate = true;
                } else if (!PlayerClocks.followed(i, Opcodes.BIPUSH, Opcodes.IF_ICMPLE)) {
                    return false;
                }
            }
        }
        return gate;
    }

    private static boolean same(AbstractInsnNode i, FieldInsnNode clock) {
        return i instanceof FieldInsnNode && ((FieldInsnNode) i).owner.equals(clock.owner)
                && ((FieldInsnNode) i).name.equals(clock.name) && ((FieldInsnNode) i).desc.equals("I");
    }

    private static void split(MethodNode m, FieldInsnNode clock) {
        for (AbstractInsnNode i : m.instructions.toArray()) {
            if (!same(i, clock)) {
                continue;
            }
            boolean put = i.getOpcode() == Opcodes.PUTFIELD;
            InsnList code = new InsnList();
            code.add(new VarInsnNode(Opcodes.ALOAD, 3));
            code.add(new LdcInsnNode(clock.name));
            code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, put ? "put" : "get",
                    "(Ljava/lang/Object;" + (put ? "I" : "") + "Ljava/lang/Object;Ljava/lang/String;)" + (put ? "V" : "I"),
                    false));
            m.instructions.insertBefore(i, code);
            m.instructions.remove(i);
        }
    }
}
