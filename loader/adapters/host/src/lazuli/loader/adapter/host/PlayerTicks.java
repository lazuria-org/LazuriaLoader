package lazuli.loader.adapter.host;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Per-tick mod hooks for every player (the automatic side split, server order step 2). A loader's
 * in-game tick hook ({@code BaseMod.OnTickInGame}) runs once for the host's own player as always;
 * when the mod's tick code reads the local player ({@code Minecraft.player}, found by following the
 * mod's own calls from the hook) and uses the world ({@code Minecraft.world}) at most to check it is
 * there and draws nothing, it then runs once per
 * guest with the player context on that guest. A hook that does not ({@link CallSplit}) still runs
 * its player-only calls once per guest.
 * Input stays on each player's own client: while a guest's pass runs, a mod asking whether a key or
 * mouse button is down hears "no". {@code side_split.once} names mod classes whose hook runs once.
 */
public final class PlayerTicks {
    /** The game-linked side: runs one call for every guest, each in its player context. */
    public interface Guests {
        void each(Runnable call);
    }

    private static final String SELF = "lazuli/loader/adapter/host/PlayerTicks";
    private static final String INPUT = "lazuli/loader/adapter/host/game/GuestInput";
    private static final Map<Class<?>, Boolean> READS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> HOOKS = new ConcurrentHashMap<>();
    private static volatile Guests guests;
    private static volatile String[] playerField;
    private static volatile Set<String> worldFields = new HashSet<>();
    private static volatile Predicate<String> game = name -> false;
    private static Set<String> once = new HashSet<>();
    private static boolean guestPass;

    private PlayerTicks() {
    }

    /** Set by the game-linked side when hosting starts: the guest runner and {@code Minecraft.player} in runtime names. */
    public static void install(Guests runner, String minecraftClass, String playerFieldName, Set<String> worldFieldNames,
            Predicate<String> gameClass, Set<String> runOnce) {
        playerField = new String[] {minecraftClass, playerFieldName};
        worldFields = worldFieldNames;
        game = gameClass;
        once = runOnce;
        guests = runner;
    }

    /** Stands in for {@code mod.OnTickInGame(minecraft)} at the loader's call site. */
    public static boolean inGame(Object mod, Object minecraft) throws Throwable {
        Method hook = HOOKS.computeIfAbsent(mod.getClass(), PlayerTicks::hook);
        boolean keep = call(hook, mod, minecraft);
        Guests runner = guests;
        if (runner == null || guestPass) {
            return keep;
        }
        if (readsPlayer(mod.getClass(), hook)) {
            runner.each(() -> guestPass(mod, () -> call(hook, mod, minecraft)));
        } else {
            java.util.List<CallSplit.Part> parts = CallSplit.parts(mod.getClass(), hook);
            if (!parts.isEmpty()) {
                runner.each(() -> guestPass(mod, () -> CallSplit.run(parts, mod, minecraft)));
            }
        }
        return keep;
    }

    /** A call that may throw anything. */
    interface Call {
        void run() throws Throwable;
    }

    private static void guestPass(Object mod, Call call) {
        guestPass = true;
        try {
            call.run();
        } catch (Throwable error) {
            throw new IllegalStateException(mod.getClass().getName() + " tick for a guest", error);
        } finally {
            guestPass = false;
        }
    }

    private static boolean call(Method hook, Object mod, Object minecraft) throws Throwable {
        try {
            return (Boolean) hook.invoke(mod, minecraft);
        } catch (java.lang.reflect.InvocationTargetException error) {
            throw error.getCause();
        }
    }

    private static Method hook(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals("OnTickInGame") && m.getParameterCount() == 1 && m.getReturnType() == boolean.class) {
                    m.setAccessible(true);
                    return m;
                }
            }
        }
        throw new IllegalStateException("no OnTickInGame in " + type.getName());
    }

    /** True while a guest's pass of a tick hook runs: input the mod asks for is not the host's. */
    public static boolean guestPass() {
        return guestPass;
    }

    private static boolean readsPlayer(Class<?> type, Method hook) {
        return READS.computeIfAbsent(type, t -> {
            boolean each = !once.contains(t.getName()) && scan(t, hook);
            System.out.println("[host] side split: " + t.getName() + "'s tick hook runs " + (each ? "for every player"
                    : "once"));
            return each;
        });
    }

    /**
     * Follows the mod's own calls from its hook, outside the game's classes: true when it reads
     * {@code Minecraft.player}, reads {@code Minecraft.world} or the open screen at most to check
     * they are there, and calls no LWJGL. A hook that reads the world may do world work, and one
     * that draws or reads input is client-side; either runs once.
     */
    static boolean scan(Class<?> type, Method hook) {
        return scan(type.getClassLoader(), hook.getDeclaringClass().getName().replace('.', '/'), hook.getName(),
                org.objectweb.asm.Type.getMethodDescriptor(hook));
    }

    /** {@link #scan(Class, Method)} from any method the class loader can read. */
    static boolean scan(ClassLoader loader, String owner, String name, String desc) {
        boolean player = false;
        String[] field = playerField;
        Deque<String[]> queue = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        queue.add(new String[] {owner, name, desc});
        while (!queue.isEmpty() && seen.size() < 400) {
            String[] m = queue.poll();
            if (!seen.add(m[0] + "." + m[1] + m[2]) || game.test(m[0]) || m[0].startsWith("java/")) {
                continue;
            }
            MethodNode node = method(loader, m[0], m[1], m[2]);
            if (node == null) {
                continue;
            }
            for (AbstractInsnNode insn : node.instructions.toArray()) {
                if (insn instanceof FieldInsnNode && insn.getOpcode() == Opcodes.GETFIELD
                        && ((FieldInsnNode) insn).owner.equals(field[0])) {
                    String read = ((FieldInsnNode) insn).name;
                    AbstractInsnNode next = insn.getNext();
                    boolean nullCheck = next != null && (next.getOpcode() == Opcodes.IFNULL || next.getOpcode() == Opcodes.IFNONNULL);
                    if (worldFields.contains(read) && !nullCheck) {
                        return false;
                    }
                    player |= read.equals(field[1]);
                }
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    if (call.owner.startsWith("org/lwjgl/")) {
                        return false;
                    }
                    queue.add(new String[] {call.owner, call.name, call.desc});
                }
            }
        }
        return player;
    }

    static boolean once(Class<?> type) {
        return once.contains(type.getName());
    }

    static boolean game(String owner) {
        return game.test(owner);
    }

    static MethodNode method(ClassLoader loader, String owner, String name, String desc) {
        for (String cls = owner; cls != null;) {
            ClassNode node = new ClassNode();
            try (InputStream in = loader.getResourceAsStream(cls + ".class")) {
                if (in == null) {
                    return null;
                }
                new ClassReader(in).accept(node, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
            } catch (IOException error) {
                return null;
            }
            for (MethodNode m : node.methods) {
                if (m.name.equals(name) && m.desc.equals(desc)) {
                    return m;
                }
            }
            cls = node.superName;
        }
        return null;
    }

    /** The loader's call site of the in-game hook, and mod input checks, rewritten to this class. */
    public static byte[] rewrite(byte[] bytes, boolean hookSites) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        boolean changed = false;
        for (MethodNode m : node.methods) {
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) {
                    continue;
                }
                MethodInsnNode call = (MethodInsnNode) insn;
                String target = null;
                if (hookSites && call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.name.equals("OnTickInGame")
                        && call.desc.endsWith(";)Z") && call.desc.indexOf(';') == call.desc.length() - 3) {
                    target = "inGame";
                } else if (call.owner.equals("org/lwjgl/input/Keyboard") && call.name.equals("isKeyDown")) {
                    target = "keyDown";
                } else if (call.owner.equals("org/lwjgl/input/Mouse") && call.name.equals("isButtonDown")) {
                    target = "buttonDown";
                }
                if (target != null) {
                    String desc = target.equals("inGame") ? "(Ljava/lang/Object;Ljava/lang/Object;)Z" : "(I)Z";
                    String owner = target.equals("inGame") ? SELF : INPUT;
                    m.instructions.set(call, new MethodInsnNode(Opcodes.INVOKESTATIC, owner, target, desc, false));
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
}
