package lazuli.loader.adapter.host;

import lazuli.loader.spi.AdapterContext;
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
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * A guest's player as a mod's code reads its height (rule {@code mods.player-eye-y}). Single player's
 * player keeps its y at its eyes, and a mod's code is written against that: a gun fires from
 * {@code y + 1.88 - height}. A guest's player on the host keeps its y at its feet, as the official
 * server's player, so the shot left from its knees and hit the floor. A mod's read of an entity's y
 * answers a guest's player's eye height; the game's own code keeps the official server's feet.
 */
public final class ModPlayerY {
    /** The class of a host's guest players; null while no host runs. */
    public static volatile Class<?> guests;

    /** Single player's eye offset of its player. */
    static final double EYES = 1.62;

    private static final String SELF = "lazuli/loader/adapter/host/ModPlayerY";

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

    static void register(AdapterContext context) {
        Mappings names = context.mappings();
        String entity = names.mapClass("official", "sn");
        String field = names.mapField("official", "sn", "aN", "D");
        java.util.Set<String> setters = new java.util.HashSet<>();
        setters.add(names.mapMethod("official", "sn", "e", "(DDD)V") + "(DDD)V");
        setters.add(names.mapMethod("official", "sn", "b", "(DDDFF)V") + "(DDDFF)V");
        setters.add(names.mapMethod("official", "sn", "c", "(DDDFF)V") + "(DDDFF)V");
        context.transforms().register("mod-player-eye-y", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.ANY,
                NetworkWorldTest.targets(context, entity), (name, bytes) -> rewrite(bytes, field, setters));
    }

    /**
     * A mod class with each read of a double field named {@code field} asking {@link #y}, and each write of
     * it or y given to a position setter ({@code name+descriptor} in {@code setters}) asking {@link #down}.
     */
    static byte[] rewrite(byte[] bytes, String field, java.util.Set<String> setters) {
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
