package lazuria.multiplayer.modcode;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Whether a mod's particle does more than show: found in its own code, as {@link HookSurvey} finds a tick hook's. */
public final class EffectSurvey {
    private final Predicate<Class<?>> ofMod;
    private final ClassLoader loader;
    private final String world;
    private final Map<String, ClassNode> read = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final Deque<MethodNode> open = new ArrayDeque<>();

    private EffectSurvey(ClassLoader loader, Predicate<Class<?>> ofMod, String world) {
        this.loader = loader;
        this.ofMod = ofMod;
        this.world = world;
    }

    /**
     * Whether the effect asks the world for entities or sets a block there: in its own methods but its constructors, or
     * in those of the mod they call, as Thaumcraft's lightning strikes from a class that keeps its branches.
     */
    public static boolean acts(Class<?> effect, Predicate<Class<?>> ofMod, String world) {
        try {
            return new EffectSurvey(effect.getClassLoader(), ofMod, world).acts(effect);
        } catch (IOException unread) {
            return true; // ticked, as single player ticks it
        }
    }

    private boolean acts(Class<?> effect) throws IOException {
        for (Class<?> type = effect; type != null && ofMod.test(type); type = type.getSuperclass()) {
            ClassNode code = code(type.getName().replace('.', '/'));
            for (MethodNode method : code == null ? new java.util.ArrayList<MethodNode>() : code.methods) {
                if (!method.name.startsWith("<")) {
                    reach(code, method);
                }
            }
        }
        while (!open.isEmpty()) {
            for (AbstractInsnNode insn : open.poll().instructions) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                if (call.owner.equals(world)) {
                    if (works(call.desc)) {
                        return true;
                    }
                } else if (!call.name.equals("<init>")) {
                    called(call);
                }
            }
        }
        return false;
    }

    /** The mod's method a call runs: the owner's own, or the nearest parent's. */
    private void called(MethodInsnNode call) throws IOException {
        for (ClassNode type = code(call.owner); type != null; type = code(type.superName)) {
            for (MethodNode method : type.methods) {
                if (method.name.equals(call.name) && method.desc.equals(call.desc)) {
                    reach(type, method);
                    return;
                }
            }
        }
    }

    private void reach(ClassNode type, MethodNode method) {
        if (seen.add(type.name + "." + method.name + method.desc)) {
            open.add(method);
        }
    }

    /** The code of a mod's class, null for any other. */
    private ClassNode code(String name) throws IOException {
        if (!read.containsKey(name)) {
            read.put(name, null);
            if (name != null && !name.startsWith("[") && ofMod(name)) {
                try (InputStream in = loader.getResourceAsStream(name + ".class")) {
                    if (in != null) {
                        ClassNode node = new ClassNode();
                        new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                        read.put(name, node);
                    }
                }
            }
        }
        return read.get(name);
    }

    private boolean ofMod(String name) {
        try {
            Class<?> type = Class.forName(name.replace('/', '.'), false, loader);
            return type.getClassLoader() != null && ofMod.test(type); // the JDK's own is no mod's
        } catch (ClassNotFoundException | LinkageError none) {
            return false; // a mod that is not installed
        }
    }

    /** By what it takes and answers: the world's lists of entities, and its block setters (a place and a number). */
    private static boolean works(String desc) {
        return desc.endsWith(")Ljava/util/List;") || desc.startsWith("(IIII") && desc.endsWith(")Z");
    }
}
