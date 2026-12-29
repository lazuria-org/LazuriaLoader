package lazuria.multiplayer.modcode;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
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

        /**
         * A replay of a mod's hook for every guest, each in its player context with the world muted:
         * what the call does to the world is discarded, what it does to that player is kept, and the
         * mod's own fields are that player's (see {@code GuestReplay}). The plain runner has no world.
         */
        default void replay(Object mod, Runnable call) {
            each(call);
        }
    }

    private static final String SELF = "lazuria/multiplayer/modcode/PlayerTicks";
    private static final String INPUT = "lazuria/multiplayer/game/modcode/GuestInput";
    private static final Map<Class<?>, Boolean> READS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Method> HOOKS = new ConcurrentHashMap<>();
    private static final Map<Class<?>, Boolean> REPLAYS = new ConcurrentHashMap<>();
    private static volatile boolean replay = true;
    private static volatile Guests guests;
    private static final Map<Class<?>, Set<String>> STATE = new ConcurrentHashMap<>();
    private static Set<String> once = new HashSet<>();
    private static boolean guestPass;

    private PlayerTicks() {
    }

    /** Set by the game-linked side when hosting starts: the guest runner and {@code Minecraft.player} in runtime names. */
    public static void install(Guests runner, String minecraftClass, String playerFieldName, Set<String> worldFieldNames,
            Predicate<String> gameClass, Set<String> runOnce) {
        HookSurvey.playerField = new String[] {minecraftClass, playerFieldName};
        HookSurvey.worldFields = worldFieldNames;
        HookSurvey.game = gameClass;
        once = runOnce;
        REPLAYS.clear();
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
            return keep;
        }
        java.util.List<CallSplit.Part> parts = CallSplit.parts(mod.getClass(), hook);
        if (!parts.isEmpty()) {
            runner.each(() -> guestPass(mod, () -> CallSplit.run(parts, mod, minecraft)));
        } else if (replays(mod.getClass(), hook)) {
            runner.replay(mod, () -> guestPass(mod, () -> call(hook, mod, minecraft)));
        }
        return keep;
    }

    /**
     * Whether a hook that runs once is replayed for each guest with the world muted: it reads the local
     * player and uses the world (a player effect mixed with world work in one method, which neither
     * the per-player run nor the call split can take apart). {@code side_split.once} names mods whose
     * hook is never replayed; {@code side_split.replay = false} turns replays off.
     */
    private static boolean replays(Class<?> type, Method hook) {
        return REPLAYS.computeIfAbsent(type, t -> {
            HookSurvey survey = once.contains(t.getName()) || !replay ? null : HookSurvey.of(t, hook);
            int found = survey == null ? 0 : survey.found;
            boolean mixed = (found & HookSurvey.PLAYER) != 0 && (found & HookSurvey.WORLD) != 0;
            boolean each = mixed && (found & HookSurvey.FOREIGN) == 0;
            if (mixed && !each) {
                System.out.println("[host] side split: " + t.getName() + "'s tick hook is not replayed for guests: it "
                        + "advances state of other mod classes (" + survey.foreign + ")");
            }
            if (each) {
                STATE.put(t, survey.statics);
                System.out.println("[host] side split: " + t.getName() + "'s tick hook runs once, then for each guest"
                        + " with the world muted" + (survey.statics.isEmpty() ? "" : "; per player too: the static "
                        + "fields of " + String.join(", ", new java.util.TreeSet<>(survey.statics))));
            }
            return each;
        });
    }

    /**
     * Mod classes that are entities: a hook writing their fields acts on the world's entities near
     * its player (a shield turning arrows away), which is that player's effect, not a mod's own state.
     */
    public static void entities(Predicate<String> isEntity) {
        HookSurvey.entity = isEntity;
    }

    /**
     * The other mod classes whose static fields a replayed hook writes (a player's state the mod keeps
     * there, such as a poison timer), which a replay keeps per player like the mod's own fields.
     */
    public static Set<String> playerState(Class<?> mod) {
        Set<String> out = STATE.get(mod);
        return out == null ? java.util.Collections.<String>emptySet() : out;
    }

    /** Whether replays are on ({@code side_split.replay}, on by default). */
    public static void replay(boolean on) {
        replay = on;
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
        return (HookSurvey.of(type, hook).found & ~HookSurvey.FOREIGN) == HookSurvey.PLAYER;
    }

    /** {@link #scan(Class, Method)} from any method the class loader can read. */
    static boolean scan(ClassLoader loader, String owner, String name, String desc) {
        return (HookSurvey.of(loader, owner, name, desc, new HashSet<String>()).found & ~HookSurvey.FOREIGN)
                == HookSurvey.PLAYER;
    }

    static boolean once(Class<?> type) {
        return once.contains(type.getName());
    }

    static boolean game(String owner) {
        return HookSurvey.game.test(owner);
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
        return rewrite(bytes, hookSites, null, null);
    }

    static byte[] rewrite(byte[] bytes, boolean hookSites, String rider, String entity) {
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
                    FieldInsnNode passenger = ModInput.rider(m, node.name, rider, entity);
                    target = passenger == null ? "keyDown" : "riderKey";
                    if (passenger != null) {
                        m.instructions.insertBefore(call, passenger.getPrevious().clone(null));
                        m.instructions.insertBefore(call, passenger.clone(null));
                    }
                } else if (call.owner.equals("org/lwjgl/input/Mouse") && call.name.equals("isButtonDown")) {
                    target = "buttonDown";
                } else if (call.owner.equals("org/lwjgl/input/Mouse") && call.name.equals("getDWheel")) {
                    target = "wheel";
                }
                if (target != null) {
                    String desc = target.equals("inGame") ? "(Ljava/lang/Object;Ljava/lang/Object;)Z"
                            : target.equals("wheel") ? "()I" : target.equals("riderKey") ? "(ILjava/lang/Object;)Z" : "(I)Z";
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
