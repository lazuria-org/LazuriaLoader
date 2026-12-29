package lazuria.mods.patches.drawing;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import lazuria.api.Adapter;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Claim;
import lazuria.api.ClassTransform;
import lazuria.api.Environment;
import lazuria.api.Mappings;
import lazuria.api.Side;
import lazuria.hooks.b173.Access;

/**
 * An entity, a block entity or an item that a mod's code fails to draw, on every client. The error ended the frame, and a guest was
 * out of its host's world: BuildCraft's beam without a picture. It is left out for 5 s instead and then tried again, what
 * it left half done in OpenGL is undone, and the log names it once for each cause. An item in a slot or a hand counts by its
 * number and damage: Railcraft lists a balancer whose picture asks for a class it no longer has, and whoever leafed to it in
 * the item list was out of the world. An error with no mod's code in it is
 * the game's own and goes on as before.
 */
public final class ModelFaultsPatch implements Adapter {
    /** In each line that tells of one: what a play looks for in a client's log. */
    public static final String MARK = " could not be drawn, left out for 5 s at a time: ";
    private static final String U = "net/minecraft/unmapped/";
    private static final long OUT = 5_000_000_000L;
    private static final long FRAME = 50_000_000L;
    private static final Map<String, Boolean> GAME = new ConcurrentHashMap<>();
    private static final Map<Object, Long> LEFT_OUT = new IdentityHashMap<>();
    /** One for each thing drawn within another: a spawner draws its mob. */
    private static final List<Before> LEVELS = new ArrayList<>();
    private static Predicate<String> game;
    private static FaultLines lines;
    private static DrawState state;
    private static Class<?> gl;
    private static String stacks;
    private static int level;

    /** How all stands before something is drawn. */
    private static final class Before {
        private final GlState open = new GlState(gl);
        private Object corners;
        private long taken;
    }

    @Override
    public String id() {
        return "mod-patch.model-faults";
    }

    @Override
    public int priority() {
        return 900;
    }

    @Override
    public Claim classify(Archive archive, Environment environment) {
        return Claim.none();
    }

    @Override
    public void configure(AdapterContext context) {
        if (context.environment().side() != Side.CLIENT) {
            return;
        }
        using(type -> {
            try {
                return context.gameClassBytes(type.replace('.', '/')) != null;
            } catch (UnsupportedOperationException unknown) {
                return true;
            }
        }, DrawState.of(context.mappings()), null, new FaultLines(context.diagnostics()));
        String stack = "L" + U + "C_88708284;";
        stacks = context.mappings().mapClass("intermediary", U + "C_88708284").replace('/', '.');
        guard(context, "C_32232284", "m_81887182", "(L" + U + "C_42232651;DDDFF)V", 1);
        guard(context, "C_73390696", "m_95164519", "(L" + U + "C_40735137;DDDF)V", 1);
        guard(context, "C_84615110", "m_28591838", "(L" + U + "C_23014920;L" + U + "C_82920792;" + stack + "II)V", 3);
        guard(context, "C_35412243", "m_36303312", "(L" + U + "C_74425583;" + stack + ")V", 2);
    }

    /** Guards the drawing of what the method takes in its local {@code thing}. */
    private static void guard(AdapterContext context, String type, String draws, String desc, int thing) {
        Mappings names = context.mappings();
        String runtime = names.mapMethod("intermediary", U + type, draws, desc);
        String takes = names.mapDescriptor("intermediary", desc);
        context.transforms().register("model-faults", ClassTransform.Phase.PATCH, 900, ClassTransform.Scope.GAME,
                java.util.Collections.singletonList(names.mapClass("intermediary", U + type)),
                (name, bytes) -> ModelGuard.guard(bytes, runtime, takes, thing));
    }

    static void using(Predicate<String> games, DrawState of, Class<?> calls, FaultLines log) {
        game = games;
        state = of;
        gl = calls;
        lines = log;
        level = 0;
        GAME.clear();
        LEVELS.clear();
        LEFT_OUT.clear();
    }

    /** How all stands before the thing is drawn, or null for one that is left out. */
    public static Object before(Object dispatcher, Object thing) {
        long now = System.nanoTime();
        if (!LEFT_OUT.isEmpty()) {
            Long since = LEFT_OUT.get(key(thing));
            if (since != null && now - since < OUT) {
                return null;
            }
        }
        if (level == LEVELS.size()) {
            LEVELS.add(first(dispatcher));
        }
        Before before = LEVELS.get(level++);
        if (before.corners == null || now - before.taken > FRAME) {
            before.taken = now;
            before.corners = state.now(dispatcher);
            before.open.take();
        }
        return before;
    }

    private static Before first(Object dispatcher) {
        if (gl == null) {
            try {
                gl = Class.forName("org.lwjgl.opengl.GL11", true, dispatcher.getClass().getClassLoader());
            } catch (ClassNotFoundException | LinkageError none) {
                // a client that draws nothing
            }
        }
        return new Before();
    }

    public static void drawn() {
        level--;
    }

    /** It threw: the frame goes on without it, unless no mod's code is in it or nothing can go on. */
    public static void failed(Object before, Object dispatcher, Object thing, Throwable error) throws Throwable {
        level--;
        if (error instanceof VirtualMachineError && !(error instanceof StackOverflowError) || error instanceof ThreadDeath
                || !mods(thing, error)) {
            throw error;
        }
        state.restore(dispatcher, ((Before) before).corners);
        ((Before) before).open.restore();
        long now = System.nanoTime();
        LEFT_OUT.values().removeIf(since -> now - since >= OUT);
        Object key = key(thing);
        LEFT_OUT.put(key, now);
        lines.tell(thing.getClass(), (key == thing ? thing.getClass().getName() : key) + MARK, error);
    }

    /** What a thing is known by: itself, or an item's number and damage, as a screen makes new stacks of the same item. */
    private static Object key(Object thing) {
        return thing != null && thing.getClass().getName().equals(stacks) ? ("the item " + Access.stack_id(thing) + ":"
                + Access.stack_metadata(thing)).intern() : thing;
    }

    /** Whether the thing is a mod's, or a mod's code was at work on it: a dropped item is the game's, its picture is not. */
    private static boolean mods(Object thing, Throwable error) {
        if (!games(thing.getClass().getName())) {
            return true;
        }
        for (StackTraceElement frame : error.getStackTrace()) {
            if (frame.getMethodName().equals(ModelGuard.OWN)) {
                return false; // what drew the thing is no longer about it
            }
            if (!games(frame.getClassName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean games(String type) {
        return GAME.computeIfAbsent(type, name -> name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.")
                || name.startsWith("org.lwjgl.") || name.startsWith("lazuria.hooks.") || game.test(name));
    }
}
