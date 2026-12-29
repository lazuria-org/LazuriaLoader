package lazuria.multiplayer.modcode;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What a mod's tick hook does, found by following its own calls outside the game's classes: whether
 * it reads the local player, uses the world, draws, and which state of the mod's other classes it
 * writes. The side split ({@link PlayerTicks}) decides from it how a hook runs for guests.
 */
final class HookSurvey {
    static volatile String[] playerField = {"", ""};
    static volatile Set<String> worldFields = new HashSet<>();
    static volatile Predicate<String> game = name -> false;
    static volatile Predicate<String> entity = name -> false;
    /** What the code does: {@link #PLAYER}, {@link #WORLD}, {@link #CLIENT}, {@link #FOREIGN}. */
    int found;
    /** The first write found to an instance field of another mod class, for the log. */
    String foreign;
    /** The other mod classes whose static fields the code writes: a player's state kept there. */
    final Set<String> statics = new HashSet<>();

    private HookSurvey() {
    }

    /** What a hook's code does, as {@link #of} finds it: reads the local player. */
    static final int PLAYER = 1;
    /** Uses the world for more than checking it is there (reads it, or works on it). */
    static final int WORLD = 2;
    /** Draws or reads input through LWJGL, or uses the open screen for more than checking it is there. */
    static final int CLIENT = 4;
    /**
     * Writes instance fields of a mod class other than the hook's own and its entities (outside
     * constructors): state of the mod's own simulation (villages, networks) that a replay would advance
     * twice. Static fields of other mod classes are kept per player instead ({@link PlayerTicks#playerState}).
     */
    static final int FOREIGN = 8;

    /** The survey of a mod's hook; the mod's own classes are its class and superclasses. */
    static HookSurvey of(Class<?> type, Method hook) {
        Set<String> own = new HashSet<>();
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            own.add(c.getName().replace('.', '/'));
        }
        return of(type.getClassLoader(), hook.getDeclaringClass().getName().replace('.', '/'), hook.getName(),
                org.objectweb.asm.Type.getMethodDescriptor(hook), own);
    }

    /**
     * What the code reachable from a method through the mod's own calls does ({@link #PLAYER},
     * {@link #WORLD}, {@link #CLIENT}), following up to 400 methods outside the game's classes.
     */
    static HookSurvey of(ClassLoader loader, String owner, String name, String desc, Set<String> own) {
        HookSurvey out = new HookSurvey();
        int found = 0;
        String foreign = null;
        String[] field = playerField;
        Deque<String[]> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(new String[] {owner, name, desc});
        while (!queue.isEmpty() && seen.size() < 400) {
            String[] m = queue.poll();
            if (!seen.add(m[0] + "." + m[1] + m[2]) || game.test(m[0]) || m[0].startsWith("java/")) {
                continue;
            }
            MethodNode node = PlayerTicks.method(loader, m[0], m[1], m[2]);
            if (node == null) {
                continue;
            }
            boolean constructor = m[1].equals("<init>") || m[1].equals("<clinit>");
            for (AbstractInsnNode insn : node.instructions.toArray()) {
                if (insn instanceof FieldInsnNode && !constructor
                        && (insn.getOpcode() == Opcodes.PUTFIELD || insn.getOpcode() == Opcodes.PUTSTATIC)) {
                    String target = ((FieldInsnNode) insn).owner;
                    if (!own.contains(target) && !game.test(target) && !target.startsWith("java/") && !framework(target)
                            && !entity.test(target)) {
                        if (insn.getOpcode() == Opcodes.PUTSTATIC) {
                            out.statics.add(target.replace('/', '.'));
                        } else {
                            found |= FOREIGN;
                            foreign = foreign != null ? foreign : target + "." + ((FieldInsnNode) insn).name + " in " + m[0]
                                    + "." + m[1];
                        }
                    }
                }
                if (insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.GETFIELD
                        && ((FieldInsnNode) insn).owner.equals(field[0])) {
                    String read = ((FieldInsnNode) insn).name;
                    AbstractInsnNode next = insn.getNext();
                    boolean nullCheck = next != null && (next.getOpcode() == Opcodes.IFNULL || next.getOpcode() == Opcodes.IFNONNULL);
                    if (worldFields.contains(read) && !nullCheck) {
                        found |= WORLD;
                    }
                    found |= read.equals(field[1]) ? PLAYER : 0;
                }
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    // A patch can send a key through the event bus. Its lifecycle flags belong to the loader.
                    if (call.owner.startsWith("lazuria/core/")) {
                        continue;
                    }
                    if (call.owner.startsWith("org/lwjgl/")) {
                        found |= CLIENT;
                        continue;
                    }
                    queue.add(new String[] {call.owner, call.name, call.desc});
                }
            }
        }
        out.found = found;
        out.foreign = foreign;
        return out;
    }

    /**
     * The loader APIs mods are written against (ModLoader and ModLoaderMP, the player and dimension
     * APIs): their own fields are caches and the current call's state (a packet being built, the
     * dimension being travelled to), not a mod's simulation. Nor are the notes our own patches keep for each player,
     * and what our own events count as a patch asks them something.
     */
    private static final String[] FRAMEWORK = {"ModLoader", "ModLoaderMp", "BaseMod", "BaseModMp", "Packet230ModLoader",
        "PlayerAPI", "PlayerBase", "DimensionBase"};

    static boolean framework(String owner) {
        for (String ours : new String[] {"lazuria/mods/patches/", "lazuria/core/", "lazuria/hooks/", "lazuria/api/"}) {
            if (owner.startsWith(ours)) {
                return true;
            }
        }
        for (String name : FRAMEWORK) {
            if (owner.equals(name)) {
                return true;
            }
        }
        return false;
    }

}
