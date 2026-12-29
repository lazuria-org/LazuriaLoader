package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.Map;
import lazuria.mods.bridge125.api.era.moves.MobMemory;
import net.minecraft.entity.mob.MobEntity;

/**
 * 1.2.5's mob AI on Beta's mobs: the goal selectors ({@code tasks}, {@code targetTasks}), the path navigation, the
 * look, movement and jump controls and the visibility cache, translated from the player's 1.2.5 JAR and made per mob
 * when first asked; and the tick that runs them. A mob whose 1.2.5 {@code isAIEnabled()} answers true runs 1.2.5's
 * AI tick in place of Beta's own ({@code aiTick}, which Beta's patched {@code mobTick} asks through {@link #aiTick});
 * any other mob, Beta's own included, runs Beta's, until a mod gives it a goal selector ({@link #given}).
 */
public final class MobAi {
    /**
     * Calamus gen2 names of the 1.2.5 classes, their ticks, and the mob methods a 1.2.5 mob overrides: 1.2.5
     * declares the three mob methods protected, and an override may stay so (Thaumcraft's tainted sheep).
     */
    private static final String GOALS = "C_21462634";
    private static final String NAVIGATION = "C_60686841";
    private static final String LOOK = "C_86243658";
    private static final String MOVEMENT = "C_35249531";
    private static final String JUMP = "C_14826546";
    private static final String VISIBILITY = "C_25519444";
    private static final String BODY = "C_94866512";
    private static final Overrides ENABLED = new Overrides("m_97725632");
    private static final Overrides SERVER_TICK = new Overrides("m_86516838");
    private static final Overrides AI_TICK = new Overrides("m_60264081");
    private static final Map<String, Method> TICKS = new java.util.concurrent.ConcurrentHashMap<>();

    private MobAi() {
    }

    private static Object make(String type, MobEntity mob) {
        try {
            Class<?> made = Vanilla.type(type);
            if (type.equals(GOALS)) {
                return made.getConstructor().newInstance();
            } else if (type.equals(NAVIGATION)) {
                return made.getConstructor(MobEntity.class, net.minecraft.world.World.class, float.class)
                        .newInstance(mob, mob.world, 16.0F);
            }
            return made.getConstructor(MobEntity.class).newInstance(mob);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the mob AI part " + type, error);
        }
    }

    /** 1.2.5's {@code tasks}: the mob's goal selector. */
    public static synchronized Object goals(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.goals != null ? p.goals : (p.goals = make(GOALS, mob));
    }

    /** 1.2.5's {@code targetTasks}: the mob's target goal selector. */
    public static synchronized Object targetGoals(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.targetGoals != null ? p.targetGoals : (p.targetGoals = make(GOALS, mob));
    }

    /** A mod that makes its own goal selector puts it in {@code tasks}. */
    public static void goals(MobEntity mob, Object goals) {
        given(mob);
        synchronized (MobAi.class) {
            MobMemory.of(mob).goals = goals;
        }
    }

    public static void targetGoals(MobEntity mob, Object goals) {
        given(mob);
        synchronized (MobAi.class) {
            MobMemory.of(mob).targetGoals = goals;
        }
    }

    /**
     * A mod gives a mob a goal selector. One of Beta's own whose 1.2.5 kind has the AI on would never look at it: from
     * now on it runs 1.2.5's, begun as 1.2.5 makes it.
     */
    private static void given(MobEntity mob) {
        if (!aiEnabled(mob)) {
            start(mob);
        }
    }

    public static synchronized Object navigation(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.navigation != null ? p.navigation : (p.navigation = make(NAVIGATION, mob));
    }

    public static synchronized Object look(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.look != null ? p.look : (p.look = make(LOOK, mob));
    }

    public static synchronized Object movement(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.movement != null ? p.movement : (p.movement = make(MOVEMENT, mob));
    }

    public static synchronized Object jump(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.jump != null ? p.jump : (p.jump = make(JUMP, mob));
    }

    public static synchronized Object visibility(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.visibility != null ? p.visibility : (p.visibility = make(VISIBILITY, mob));
    }

    /**
     * 1.2.5's {@code bodyHelper}, kept for a mod that reads or replaces it; Beta's mob tick turns the body as
     * Beta's does, so a body helper's own turning is not run.
     */
    public static synchronized Object body(MobEntity mob) {
        MobMemory p = MobMemory.of(mob);
        return p.body != null ? p.body : (p.body = make(BODY, mob));
    }

    /** A mod's own part in place of 1.2.5's (Dragon Mounts sets its move and body helpers by reflection). */
    public static synchronized void navigation(MobEntity mob, Object part) {
        MobMemory.of(mob).navigation = part;
    }

    public static synchronized void look(MobEntity mob, Object part) {
        MobMemory.of(mob).look = part;
    }

    public static synchronized void movement(MobEntity mob, Object part) {
        MobMemory.of(mob).movement = part;
    }

    public static synchronized void jump(MobEntity mob, Object part) {
        MobMemory.of(mob).jump = part;
    }

    public static synchronized void visibility(MobEntity mob, Object part) {
        MobMemory.of(mob).visibility = part;
    }

    public static synchronized void body(MobEntity mob, Object part) {
        MobMemory.of(mob).body = part;
    }

    /** The Beta mob a mod mob is built on (runtime name) to the starter of its 1.2.5 AI tasks (adapter's VanillaAi). */
    private static final Map<String, Method> STARTERS = new java.util.HashMap<>();

    /** {@code mod.init}: each starter by the Beta mob it starts. */
    public static synchronized void starters(Map<String, String> table) throws ReflectiveOperationException {
        for (Map.Entry<String, String> e : table.entrySet()) {
            Class<?> type = Class.forName(e.getValue(), true, MobAi.class.getClassLoader());
            for (Method m : type.getMethods()) {
                if (m.getName().equals("start")) {
                    STARTERS.put(e.getKey(), m);
                }
            }
        }
    }

    /**
     * A mod mob's game parent was built ({@code Mobs.startHealth}): the rest of the 1.2.5 parent's constructor runs,
     * its AI tasks (Thaumcraft's Brainy Zombie gets the 1.2.5 zombie's), and the mob runs 1.2.5's AI as 1.2.5 does.
     */
    public static void start(MobEntity mob) {
        Method starter = null;
        synchronized (MobAi.class) {
            for (Class<?> c = mob.getClass(); c != null && starter == null; c = c.getSuperclass()) {
                starter = STARTERS.get(c.getName());
            }
            if (starter == null) {
                return;
            }
            MobMemory.of(mob).started = true;
        }
        Overrides.call(starter, null, mob, mob.world);
    }

    /** Whether it is one of Beta's own mobs that runs Beta's AI, where its 1.2.5 kind runs the tasks of 1.2.5's. */
    static synchronized boolean betas(MobEntity mob) {
        return mob instanceof net.minecraft.entity.mob.PathFinderMobEntity && STARTERS.containsKey(mob.getClass().getName())
                && !MobMemory.started(mob);
    }

    /**
     * 1.2.5's {@code isAIEnabled()}: the mob's override, else true for a mod mob built on a game mob whose 1.2.5
     * answer is true ({@link #start}), else false, as 1.2.5's own mobs before the AI.
     */
    public static boolean aiEnabled(MobEntity mob) {
        Method own = ENABLED.declared(mob);
        return own != null ? (Boolean) Overrides.call(own, mob) : MobMemory.started(mob);
    }

    public static boolean aiEnabledSuper(MobEntity mob) {
        return MobMemory.started(mob);
    }

    /** Beta's mob tick asks for the AI tick: 1.2.5's for a mob with the AI enabled, else Beta's {@code aiTick}. */
    public static void aiTick(MobEntity mob) {
        if (!aiEnabled(mob)) {
            mob.aiTick();
            return;
        }
        Method own = SERVER_TICK.declared(mob);
        if (own != null) {
            Overrides.call(own, mob);
        } else {
            serverTickAiSuper(mob);
        }
    }

    public static void serverTickAi(MobEntity mob) {
        aiTick(mob);
    }

    /**
     * 1.2.5's {@code updateAITasks()}: the mob may despawn, then its visibility cache clears, its target goals and
     * goals run, its path moves on, its own {@code updateAITick()} runs, and its movement, look and jump controls act.
     */
    public static void serverTickAiSuper(MobEntity mob) {
        mob.checkDespawn();
        tick(visibility(mob), "m_99756400");
        tick(targetGoals(mob), "m_64940439");
        tick(goals(mob), "m_64940439");
        tick(navigation(mob), "m_43690173");
        mobAiTick(mob);
        tick(movement(mob), "m_02873511");
        tick(look(mob), "m_21162753");
        tick(jump(mob), "m_34351170");
    }

    /** 1.2.5's {@code updateAITick()}: the mob's override, else nothing. */
    public static void mobAiTick(MobEntity mob) {
        Method own = AI_TICK.declared(mob);
        if (own != null) {
            Overrides.call(own, mob);
        }
    }

    public static void mobAiTickSuper(MobEntity mob) {
        // 1.2.5's living entity does nothing here
    }

    private static void tick(Object part, String name) {
        Method method = TICKS.computeIfAbsent(part.getClass().getName() + "." + name, key -> {
            try {
                return part.getClass().getMethod(name);
            } catch (NoSuchMethodException error) {
                throw new IllegalStateException("1.2.5 bridge: " + key, error);
            }
        });
        Overrides.call(method, part);
    }
}
