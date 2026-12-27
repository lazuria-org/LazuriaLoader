package lazuria.mods.stationapi.compat.worlds;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.mods.stationapi.compat.blocks.StationBlocks;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code entities.classic-animals} (docs/resolver/worlds.md, "Classic animals"): a classic mod's animal answers
 * a player's click itself. Better Than Modern takes the player's click on any animal and runs its feeding in place
 * of the animal's own answer, so no classic animal could be ridden, opened or fed: the Aether's phyg took no
 * saddle's rider and Thaumcraft's travelling trunk did not open. Where the animal's class, or one it extends, is a
 * classic mod's with an answer of its own, the click goes to it; the feeding still runs where that answer ends in
 * the game animal's. The game's animals and StationAPI mods' stay Better Than Modern's, as in its own pack.
 */
public final class ClassicAnimals {
    public static final String PLAYER = "net/minecraft/unmapped/C_40996800";
    private static final String ANIMAL = "net/minecraft/unmapped/C_28253310";
    private static final String INTERACT = "m_18370723";
    private static final String FEEDING = "btm$interact";
    private static final Map<Class<?>, Boolean> OWN = new ConcurrentHashMap<>();

    private ClassicAnimals() {
    }

    /** Whether the clicked {@code entity} is an animal for Better Than Modern's feeding. */
    public static boolean fed(Object entity, boolean animal) {
        return animal && !OWN.computeIfAbsent(entity.getClass(), type -> answers(type, INTERACT));
    }

    /** Whether the nearest {@code name} a player's click on {@code type} reaches is a classic mod's. */
    static boolean answers(Class<?> type, String name) {
        for (Class<?> c = type; c != null && StationBlocks.ofClassic(c.getName()); c = c.getSuperclass()) {
            try {
                for (Method method : c.getDeclaredMethods()) {
                    if (method.getName().equals(name) && method.getParameterCount() == 1 && !method.isBridge()) {
                        return true;
                    }
                }
            } catch (LinkageError unreadable) {
                return true; // a class of an absent mod in its signatures: the game's own call finds the answer
            }
        }
        return false;
    }

    /** The player's click: Better Than Modern's test for an animal goes through {@link #fed}. */
    public static byte[] click(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) {
            if (!feeds(method)) {
                continue;
            }
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn.getOpcode() == Opcodes.INSTANCEOF
                        && ((org.objectweb.asm.tree.TypeInsnNode) insn).desc.equals(ANIMAL)) {
                    method.instructions.insertBefore(insn, new InsnNode(Opcodes.DUP));
                    InsnList ask = new InsnList();
                    ask.add(new MethodInsnNode(Opcodes.INVOKESTATIC, ClassicAnimals.class.getName().replace('.', '/'),
                            "fed", "(Ljava/lang/Object;Z)Z", false));
                    method.instructions.insert(insn, ask);
                    changed = true;
                }
            }
        }
        if (!changed) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    private static boolean feeds(MethodNode method) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals(FEEDING)) {
                return true;
            }
        }
        return false;
    }
}
