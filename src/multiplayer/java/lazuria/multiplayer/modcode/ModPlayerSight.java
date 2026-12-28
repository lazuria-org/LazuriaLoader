package lazuria.multiplayer.modcode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lazuria.api.AdapterContext;
import lazuria.api.Mappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A guest's player as a mod's code asks the game of it (rule {@code mods.player-eye-y}): {@link ModPlayerY} answers a
 * read of its y, but the game's own methods read the feet it stands on. A ray cast from {@code getPosition} left from
 * the guest's feet and passed under what it looked at, and a distance was measured from there. While such a method
 * answers a mod, the guest's player stands as single player's does.
 */
public final class ModPlayerSight {
    /** A guest's player, which can stand for a moment with its y at its eyes. */
    public interface Body {
        /** Takes single player's height, and answers what {@link #stand} needs to give the feet back. */
        double[] rise();

        void stand(double[] feet);
    }

    private static final String SELF = "lazuria/multiplayer/modcode/ModPlayerSight";
    private static final String ENTITY = "net/minecraft/unmapped/C_42232651";
    private static final String MOB = "net/minecraft/unmapped/C_74425583";
    /** The game's methods that answer from where an entity's y and eye offset are: class, name, descriptor. */
    private static final String[][] ASKED = {
        {MOB, "m_63524710", "(F)Lnet/minecraft/unmapped/C_94584382;"},
        {MOB, "m_46210135", "(DF)Lnet/minecraft/unmapped/C_24654288;"},
        {ENTITY, "m_22973163", "(L" + ENTITY + ";)F"}, {ENTITY, "m_10588239", "(L" + ENTITY + ";)D"},
        {ENTITY, "m_84092620", "(DDD)D"}, {ENTITY, "m_65039111", "(DDD)D"}};

    private ModPlayerSight() {
    }

    public static double[] rise(Object entity) {
        return entity instanceof Body ? ((Body) entity).rise() : null;
    }

    public static void stand(Object entity, double[] feet) {
        if (feet != null) {
            ((Body) entity).stand(feet);
        }
    }

    static void register(AdapterContext context) {
        Mappings names = context.mappings();
        Set<String> asked = new HashSet<>();
        Set<String> found = new HashSet<>();
        for (String[] method : ASKED) {
            String name = names.mapMethod("intermediary", method[0], method[1], method[2]);
            asked.add(name + names.mapDescriptor("intermediary", method[2]));
            found.add(name);
        }
        NetworkWorldTest.register(context, "mod-player-eye-sight", (name, bytes) -> rewrite(bytes, asked),
                found.toArray(new String[0]));
    }

    /** A mod class whose calls of those methods ({@code name+descriptor}) go through a method of its own, else null. */
    public static byte[] rewrite(byte[] bytes, Set<String> asked) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) {
            return null;
        }
        boolean frames = (node.version & 0xFFFF) >= Opcodes.V1_6;
        Map<String, MethodNode> added = new HashMap<>();
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() != Opcodes.INVOKEVIRTUAL
                        || !asked.contains(((MethodInsnNode) insn).name + ((MethodInsnNode) insn).desc)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                MethodNode through = added.computeIfAbsent(call.owner + "." + call.name + call.desc,
                        key -> through("lazuria$sight" + added.size(), call, frames));
                method.instructions.set(insn, new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, through.name,
                        through.desc, false));
            }
        }
        if (added.isEmpty()) {
            return null;
        }
        node.methods.addAll(added.values());
        ClassWriter out = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(out);
        return out.toByteArray();
    }

    /**
     * The call within a method of its receiver and arguments: each entity among them rises, answers and stands again,
     * also when the call throws.
     */
    private static MethodNode through(String name, MethodInsnNode call, boolean frames) {
        Type[] own = Type.getArgumentTypes(call.desc);
        Type[] all = new Type[own.length + 1];
        all[0] = Type.getObjectType(call.owner);
        System.arraycopy(own, 0, all, 1, own.length);
        Type answer = Type.getReturnType(call.desc);
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, name,
                Type.getMethodDescriptor(answer, all), null, null);
        java.util.List<Object> locals = new java.util.ArrayList<>();
        int first = 0;
        for (Type type : all) {
            locals.add(type.getSort() == Type.OBJECT ? type.getInternalName() : type.getSort() == Type.DOUBLE
                    ? Opcodes.DOUBLE : type.getSort() == Type.FLOAT ? Opcodes.FLOAT : Opcodes.INTEGER);
            first += type.getSize();
        }
        int feet = first;
        int slot = 0;
        for (Type type : all) {
            if (type.getSort() == Type.OBJECT) {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "rise", "(Ljava/lang/Object;)[D", false));
                m.instructions.add(new VarInsnNode(Opcodes.ASTORE, feet++));
                locals.add("[D");
            }
            slot += type.getSize();
        }
        LabelNode start = new LabelNode();
        LabelNode end = new LabelNode();
        LabelNode thrown = new LabelNode();
        m.tryCatchBlocks.add(new TryCatchBlockNode(start, end, thrown, null));
        m.instructions.add(start);
        slot = 0;
        for (Type type : all) {
            m.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), slot));
            slot += type.getSize();
        }
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, call.owner, call.name, call.desc, false));
        m.instructions.add(end);
        stands(m, all, first);
        m.instructions.add(new InsnNode(answer.getOpcode(Opcodes.IRETURN)));
        m.instructions.add(thrown);
        if (frames) {
            m.instructions.add(new FrameNode(Opcodes.F_FULL, locals.size(), locals.toArray(), 1,
                    new Object[] {"java/lang/Throwable"}));
        }
        stands(m, all, first);
        m.instructions.add(new InsnNode(Opcodes.ATHROW));
        return m;
    }

    /** Each entity among the arguments stands on its feet again; what lies on the stack stays. */
    private static void stands(MethodNode m, Type[] all, int feet) {
        int slot = 0;
        for (Type type : all) {
            if (type.getSort() == Type.OBJECT) {
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, slot));
                m.instructions.add(new VarInsnNode(Opcodes.ALOAD, feet++));
                m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, SELF, "stand", "(Ljava/lang/Object;[D)V", false));
            }
            slot += type.getSize();
        }
    }
}
