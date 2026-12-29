package lazuria.mods.patches;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import lazuria.api.Mappings;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Notes a classic mod keeps on an item singleton or its class. Only fields named by a versioned patch
 * qualify. The initial value stays on the item so a new guest never starts with somebody else's mode.
 */
public final class PersonalFields implements Opcodes {
    private static final String GAME = "net/minecraft/client/Minecraft";
    private static final String SELF = "lazuria/mods/patches/PersonalFields";
    private static final Map<Object, Map<String, Object>> NOTES = new WeakHashMap<>();

    private PersonalFields() {
    }

    private static Map<String, Object> notes(Object player) {
        return NOTES.computeIfAbsent(player, p -> new HashMap<>());
    }

    public static Object read(Object initial, Object player, String field) {
        Object value = notes(player).getOrDefault(field, initial);
        return value instanceof WeakReference ? ((WeakReference<?>) value).get() : value;
    }

    public static void write(Object value, Object player, String field) {
        // A machine under a meter belongs to its world. The note must let that world go.
        boolean scalar = value instanceof Number || value instanceof Boolean;
        notes(player).put(field, scalar ? value : new WeakReference<>(value));
    }

    /** Some versions of a mod count all timers in a single world hook. */
    public static void countDown(String field) {
        for (Map<String, Object> notes : NOTES.values()) {
            Object left = notes.get(field);
            if (left instanceof Integer && (Integer) left > 0) {
                notes.put(field, (Integer) left - 1);
            }
        }
    }

    /** Replace reads and writes in all consumers of the selected fields, leaving initialization alone. */
    public static boolean split(ClassNode node, Mappings names, BiPredicate<String, String> selected) {
        return split(node, selected, (method, call) -> {
            String game = names.mapClass("official", GAME);
            call.add(new MethodInsnNode(INVOKESTATIC, "ModLoader", "getMinecraftInstance", "()L" + game + ";", false));
            call.add(new FieldInsnNode(GETFIELD, game, names.mapField("official", GAME, "h", "Ldc;"),
                    names.mapDescriptor("official", "Ldc;")));
        });
    }

    /** An item may outlive a use. Its stack is also available on later inventory ticks. */
    public static boolean split(ClassNode node, BiPredicate<String, String> selected, BiConsumer<MethodNode, InsnList> key) {
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (method.name.startsWith("<")) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (!(insn instanceof FieldInsnNode)) {
                    continue;
                }
                FieldInsnNode f = (FieldInsnNode) insn;
                if (!selected.test(f.owner, f.name)) {
                    continue;
                }
                String box = wrapper(f.desc);
                boolean put = f.getOpcode() == PUTSTATIC || f.getOpcode() == PUTFIELD;
                InsnList call = new InsnList();
                if (box != null) {
                    call.add(new MethodInsnNode(INVOKESTATIC, box, "valueOf", "(" + f.desc + ")L" + box + ";", false));
                }
                if (f.getOpcode() == PUTFIELD) {
                    call.add(new InsnNode(SWAP));
                    call.add(new InsnNode(POP));
                }
                key.accept(method, call);
                call.add(new LdcInsnNode(f.owner + "." + f.name));
                call.add(new MethodInsnNode(INVOKESTATIC, SELF, put ? "write" : "read",
                        "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)" + (put ? "V" : "Ljava/lang/Object;"), false));
                if (!put) {
                    Type type = Type.getType(f.desc);
                    call.add(new TypeInsnNode(CHECKCAST, box == null ? type.getInternalName() : box));
                    if (box != null) {
                        call.add(new MethodInsnNode(INVOKEVIRTUAL, box, type.getClassName() + "Value", "()" + f.desc, false));
                    }
                }
                method.instructions.insert(f, call);
                if (put) {
                    method.instructions.remove(f);
                }
                changed = true;
            }
        }
        return changed;
    }

    private static String wrapper(String type) {
        switch (type) {
            case "I": return "java/lang/Integer";
            case "S": return "java/lang/Short";
            case "Z": return "java/lang/Boolean";
            case "D": return "java/lang/Double";
            case "F": return "java/lang/Float";
            case "J": return "java/lang/Long";
            default: return null;
        }
    }
}
