package lazuria.multiplayer.modcode;

import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A guest's player as a mod's code reads its height (rule {@code mods.player-eye-y}). Single player's
 * player keeps its y at its eyes, and a mod's code is written against that: a gun fires from
 * {@code y + 1.88 - height}. A guest's player on the host keeps its y at its feet, as the official
 * server's player, so the shot left from its knees and hit the floor. A mod's read of an entity's y
 * answers a guest's player's eye height, and its eye offset and eye height read as single player's
 * player's ({@code y - offset} its feet, {@code y + eyes} its view): a slime egg thrown from
 * {@code y + eyes} leaves where it does in single player; so does its height on a mount, its offset less half a block,
 * which IC2's teleporter adds to the place it sends a player to. The game's own code keeps the official
 * server's feet, no offset, and eyes 1.62 above the feet.
 */
public final class ModPlayerY {
    /** The class of a host's guest players; null while no host runs. */
    public static volatile Class<?> guests;

    /** Single player's eye offset of its player: its y above its feet, a float as the game keeps it. */
    static final float OFFSET = 1.62f;
    /** Single player's eye offset of its player, as its y adds it. */
    static final double EYES = OFFSET;
    /** Single player's player's eye height: its eyes above its y, which is already at the eyes. */
    static final float VIEW = 0.12f;

    private static final String SELF = "lazuria/multiplayer/modcode/ModPlayerY";

    /**
     * The game's setters of a place that take the y as the field keeps it, by their official names. The third of its
     * kind ({@code setLocationAndAngles}) takes the feet and adds the eye offset itself: a guest's is none on the host, so
     * the y it is given is the guest's already. Lowered too, it put a guest under the floor of where a mod sent it.
     */
    static final String[][] SETTERS = {{"e", "(DDD)V"}, {"b", "(DDDFF)V"}};

    /** Whether a setter of the game, by its official name and descriptor, is told of the eyes. */
    public static boolean takesEyes(String setter) {
        return java.util.Arrays.stream(SETTERS).anyMatch(known -> (known[0] + known[1]).equals(setter));
    }

    private ModPlayerY() {
    }

    /** The rewritten write: a y a mod gives a guest's player back at its feet, any other as it is. */
    public static double down(Object entity, double y) {
        Class<?> g = guests;
        return g != null && g.isInstance(entity) ? y - EYES : y;
    }

    /** The rewritten read: a guest player's y at its eyes, any other value as it is. */
    public static double y(Object entity, double y) {
        Class<?> g = guests;
        return g != null && g.isInstance(entity) ? y + EYES : y;
    }

    /** The rewritten read of the eye offset: single player's for a guest's player, any other as it is. */
    public static float offset(Object entity, float offset) {
        Class<?> g = guests;
        return g != null && g.isInstance(entity) ? OFFSET : offset;
    }

    /** The rewritten height of an entity on its mount: single player's for a guest's player, any other as it is. */
    public static double ride(Object entity, double height) {
        return y(entity, height);
    }

    /** The rewritten eye height: single player's for a guest's player, any other as it is. */
    public static float eyes(Object entity, float eyes) {
        Class<?> g = guests;
        return g != null && g.isInstance(entity) ? VIEW : eyes;
    }

    public static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String entity = names.mapClass("official", "sn");
        String field = names.mapField("official", "sn", "aN", "D");
        String offset = names.mapField("official", "sn", "bf", "F");
        String eyes = names.mapMethod("official", "sn", "w", "()F");
        String ride = names.mapMethod("official", "sn", "I", "()D");
        java.util.Set<String> setters = new java.util.HashSet<>();
        for (String[] setter : SETTERS) {
            setters.add(names.mapMethod("official", "sn", setter[0], setter[1]) + setter[1]);
        }
        // a mod reads the y of a living entity or a player as often as an entity's: the member names choose
        NetworkWorldTest.register(context, "mod-player-eye-y", (name, bytes) -> rewrite(bytes, field, offset, eyes,
                ride, setters), entity, field, offset, eyes, ride);
        ModPlayerSight.register(context);
    }

    /**
     * A mod class with each read of a double field named {@code field} asking {@link #y}, each write of it
     * or y given to a position setter ({@code name+descriptor} in {@code setters}) asking {@link #down}, each
     * read of a float field named {@code offset} asking {@link #offset}, and each virtual call of a
     * {@code ()F} method named {@code eyes} asking {@link #eyes}, and of a {@code ()D} method named {@code ride}
     * asking {@link #ride}.
     */
    public static byte[] rewrite(byte[] bytes, String field, String offset, String eyes, String ride,
            java.util.Set<String> setters) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            InsnList code = method.instructions;
            for (AbstractInsnNode insn = code.getFirst(); insn != null; insn = insn.getNext()) {
                if (insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).name.equals(field)
                        && ((FieldInsnNode) insn).desc.equals("D")) {
                    // the reader stays below the value: [entity] -> [entity, entity] -> [entity, y] -> [y]
                    code.insertBefore(insn, new InsnNode(Opcodes.DUP));
                    MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "y", "(Ljava/lang/Object;D)D", false);
                    code.insert(insn, call);
                    insn = call;
                    changed = true;
                } else if (insn.getOpcode() == Opcodes.GETFIELD && ((FieldInsnNode) insn).name.equals(offset)
                        && ((FieldInsnNode) insn).desc.equals("F")) {
                    insn = ask(code, insn, "offset");
                    changed = true;
                } else if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals(eyes)
                        && ((MethodInsnNode) insn).desc.equals("()F")) {
                    insn = ask(code, insn, "eyes");
                    changed = true;
                } else if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL && ((MethodInsnNode) insn).name.equals(ride)
                        && ((MethodInsnNode) insn).desc.equals("()D")) {
                    insn = ask(code, insn, "ride");
                    changed = true;
                } else if (insn.getOpcode() == Opcodes.PUTFIELD && ((FieldInsnNode) insn).name.equals(field)
                        && ((FieldInsnNode) insn).desc.equals("D")) {
                    lower(method, insn, 0);
                    changed = true;
                } else if (insn.getOpcode() == Opcodes.INVOKEVIRTUAL
                        && setters.contains(((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc)) {
                    lower(method, insn, ((MethodInsnNode) insn).desc.endsWith("FF)V") ? 2 : 1);
                    changed = true;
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

    /**
     * Keeps the entity a read {@code at} of a float or a double consumes below it and hands both to {@code method}:
     * [entity] -> [entity, entity] -> [entity, value] -> [value]. Answers the inserted call.
     */
    private static AbstractInsnNode ask(InsnList code, AbstractInsnNode at, String method) {
        code.insertBefore(at, new InsnNode(Opcodes.DUP));
        String of = method.equals("ride") ? "D" : "F";
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, method, "(Ljava/lang/Object;" + of + ")" + of,
                false);
        code.insert(at, call);
        return call;
    }

    /**
     * Lowers the y {@code at} takes for a guest. Its operands are a field write's (entity, y) for shape 0, a
     * setter's (entity, x, y, z) for shape 1, or (entity, x, y, z, yaw, pitch) for shape 2.
     */
    private static void lower(MethodNode method, AbstractInsnNode at, int shape) {
        org.objectweb.asm.Type[] tail = shape == 0 ? new org.objectweb.asm.Type[0]
                : shape == 1 ? new org.objectweb.asm.Type[] {org.objectweb.asm.Type.DOUBLE_TYPE}
                : new org.objectweb.asm.Type[] {org.objectweb.asm.Type.DOUBLE_TYPE, org.objectweb.asm.Type.FLOAT_TYPE,
                        org.objectweb.asm.Type.FLOAT_TYPE};
        InsnList code = new InsnList();
        int slot = method.maxLocals;
        int[] slots = new int[tail.length];
        for (int i = tail.length - 1; i >= 0; i--) { // the values above the y, top first
            slots[i] = slot;
            code.add(new org.objectweb.asm.tree.VarInsnNode(tail[i].getOpcode(Opcodes.ISTORE), slot));
            slot += tail[i].getSize();
        }
        int y = slot;
        code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DSTORE, y)); // the y
        slot += 2;
        int x = -1;
        if (shape != 0) { // a setter: an x lies between the entity and the y
            x = slot;
            code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DSTORE, x));
            slot += 2;
        }
        code.add(new InsnNode(Opcodes.DUP)); // the entity, kept for the call
        code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DLOAD, y));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "down", "(Ljava/lang/Object;D)D", false));
        code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DSTORE, y));
        if (x >= 0) {
            code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DLOAD, x));
        }
        code.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.DLOAD, y));
        for (int i = 0; i < tail.length; i++) {
            code.add(new org.objectweb.asm.tree.VarInsnNode(tail[i].getOpcode(Opcodes.ILOAD), slots[i]));
        }
        method.maxLocals = slot;
        method.instructions.insertBefore(at, code);
    }
}
