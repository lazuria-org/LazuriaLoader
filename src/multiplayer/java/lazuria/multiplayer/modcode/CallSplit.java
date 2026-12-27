package lazuria.multiplayer.modcode;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * The side split at the call level, for a tick hook that runs once because it also does world work:
 * the calls it makes straight from its body, before any branch, to a mod method of its own that
 * {@link PlayerTicks#scan} finds player-only (it reads the local player, uses the world and the
 * screen at most to check they are there, calls no LWJGL), returns nothing and takes only the mod
 * and the hook's {@code Minecraft} are called again for each guest, in the hook's order, with the
 * player context on that guest. The world part keeps running once.
 */
final class CallSplit {
    /** A player-only call: the method and, for its receiver (unless static) and each argument, local 0 or 1. */
    static final class Part {
        final Method method;
        final int[] locals;

        Part(Method method, int[] locals) {
            this.method = method;
            this.locals = locals;
        }
    }

    private static final Map<Class<?>, List<Part>> PARTS = new ConcurrentHashMap<>();

    private CallSplit() {
    }

    static List<Part> parts(Class<?> type, Method hook) {
        return PARTS.computeIfAbsent(type, t -> {
            List<Part> out = PlayerTicks.once(t) ? Collections.<Part>emptyList() : find(t, hook);
            if (!out.isEmpty()) {
                List<String> names = new ArrayList<>();
                for (Part p : out) {
                    names.add(p.method.getName());
                }
                System.out.println("[host] side split: " + t.getName() + "'s tick hook runs once; per player: "
                        + String.join(", ", names));
            }
            return out;
        });
    }

    private static List<Part> find(Class<?> type, Method hook) {
        List<Part> out = new ArrayList<>();
        ClassLoader loader = type.getClassLoader();
        MethodNode body = PlayerTicks.method(loader, hook.getDeclaringClass().getName().replace('.', '/'), hook.getName(),
                Type.getMethodDescriptor(hook));
        if (body == null) {
            return out;
        }
        AbstractInsnNode[] insns = body.instructions.toArray();
        for (int i = 0; i < insns.length; i++) {
            AbstractInsnNode insn = insns[i];
            if (insn instanceof JumpInsnNode || insn instanceof TableSwitchInsnNode || insn instanceof LookupSwitchInsnNode) {
                break;
            }
            if (!(insn instanceof MethodInsnNode)) {
                continue;
            }
            MethodInsnNode call = (MethodInsnNode) insn;
            int[] locals = locals(insns, i, call);
            if (call.owner.startsWith("java/") || call.owner.startsWith("org/lwjgl/") || PlayerTicks.game(call.owner)
                    || Type.getReturnType(call.desc) != Type.VOID_TYPE || locals == null
                    || !PlayerTicks.scan(loader, call.owner, call.name, call.desc)) {
                continue;
            }
            Method m = reflect(loader, call);
            if (m != null) {
                out.add(new Part(m, locals));
            }
        }
        return out;
    }

    /**
     * The locals the call's values come from, receiver first, when each is the mod ({@code this}, local
     * 0) or the hook's {@code Minecraft} (local 1) loaded right before the call; {@code null} otherwise.
     */
    private static int[] locals(AbstractInsnNode[] insns, int at, MethodInsnNode call) {
        int[] out = new int[Type.getArgumentTypes(call.desc).length + (call.getOpcode() == Opcodes.INVOKESTATIC ? 0 : 1)];
        int i = at - 1;
        for (int n = out.length - 1; n >= 0; n--, i--) {
            while (i >= 0 && insns[i].getOpcode() < 0) {
                i--;
            }
            if (i < 0 || insns[i].getOpcode() != Opcodes.ALOAD || ((VarInsnNode) insns[i]).var > 1) {
                return null;
            }
            out[n] = ((VarInsnNode) insns[i]).var;
        }
        return out;
    }

    private static Method reflect(ClassLoader loader, MethodInsnNode call) {
        try {
            Class<?> owner = Class.forName(call.owner.replace('/', '.'), false, loader);
            Type[] args = Type.getArgumentTypes(call.desc);
            for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (m.getName().equals(call.name) && Type.getMethodDescriptor(m).equals(call.desc)
                            && m.getParameterCount() == args.length) {
                        m.setAccessible(true);
                        return m;
                    }
                }
            }
        } catch (ClassNotFoundException | LinkageError error) {
            return null;
        }
        return null;
    }

    /** One guest's pass: the player-only calls, each given the mod and the {@code Minecraft} the hook got. */
    static void run(List<Part> parts, Object mod, Object minecraft) throws Throwable {
        for (Part p : parts) {
            boolean virtual = !Modifier.isStatic(p.method.getModifiers());
            Object[] args = new Object[p.method.getParameterCount()];
            for (int i = 0; i < args.length; i++) {
                args[i] = p.locals[i + (virtual ? 1 : 0)] == 0 ? mod : minecraft;
            }
            try {
                p.method.invoke(virtual ? (p.locals[0] == 0 ? mod : minecraft) : null, args);
            } catch (InvocationTargetException error) {
                throw error.getCause();
            }
        }
    }
}
