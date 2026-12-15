package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.mob.MobEntity;

/**
 * 1.2.5's mob AI on Beta's mobs: the goal selectors ({@code tasks}, {@code targetTasks}), the path navigation, the
 * look, movement and jump controls and the visibility cache, translated from the player's 1.2.5 JAR and made per mob
 * when first asked; and the tick that runs them. A mob whose 1.2.5 {@code isAIEnabled()} answers true runs 1.2.5's
 * AI tick in place of Beta's own ({@code aiTick}, which Beta's patched {@code mobTick} asks through {@link #aiTick});
 * any other mob, Beta's own included, runs Beta's.
 */
public final class MobAi {
    /** Calamus gen2 names of the 1.2.5 classes, their ticks, and the mob methods a 1.2.5 mob overrides. */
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

    /** A mob's 1.2.5 AI parts, made when first asked. */
    private static final class Parts {
        Object goals;
        Object targetGoals;
        Object navigation;
        Object look;
        Object movement;
        Object jump;
        Object visibility;
        Object body;
    }

    private static final Map<MobEntity, Parts> PARTS = new WeakHashMap<>();

    private MobAi() {
    }

    private static synchronized Parts of(MobEntity mob) {
        return PARTS.computeIfAbsent(mob, m -> new Parts());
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
        Parts p = of(mob);
        return p.goals != null ? p.goals : (p.goals = make(GOALS, mob));
    }

    /** 1.2.5's {@code targetTasks}: the mob's target goal selector. */
    public static synchronized Object targetGoals(MobEntity mob) {
        Parts p = of(mob);
        return p.targetGoals != null ? p.targetGoals : (p.targetGoals = make(GOALS, mob));
    }

    /** A mod that makes its own goal selector puts it in {@code tasks}. */
    public static synchronized void goals(MobEntity mob, Object goals) {
        of(mob).goals = goals;
    }

    public static synchronized void targetGoals(MobEntity mob, Object goals) {
        of(mob).targetGoals = goals;
    }

    public static synchronized Object navigation(MobEntity mob) {
        Parts p = of(mob);
        return p.navigation != null ? p.navigation : (p.navigation = make(NAVIGATION, mob));
    }

    public static synchronized Object look(MobEntity mob) {
        Parts p = of(mob);
        return p.look != null ? p.look : (p.look = make(LOOK, mob));
    }

    public static synchronized Object movement(MobEntity mob) {
        Parts p = of(mob);
        return p.movement != null ? p.movement : (p.movement = make(MOVEMENT, mob));
    }

    public static synchronized Object jump(MobEntity mob) {
        Parts p = of(mob);
        return p.jump != null ? p.jump : (p.jump = make(JUMP, mob));
    }

    public static synchronized Object visibility(MobEntity mob) {
        Parts p = of(mob);
        return p.visibility != null ? p.visibility : (p.visibility = make(VISIBILITY, mob));
    }

    /**
     * 1.2.5's {@code bodyHelper}, kept for a mod that reads or replaces it; Beta's mob tick turns the body as
     * Beta's does, so a body helper's own turning is not run.
     */
    public static synchronized Object body(MobEntity mob) {
        Parts p = of(mob);
        return p.body != null ? p.body : (p.body = make(BODY, mob));
    }

    /** A mod's own part in place of 1.2.5's (Dragon Mounts sets its move and body helpers by reflection). */
    public static synchronized void navigation(MobEntity mob, Object part) {
        of(mob).navigation = part;
    }

    public static synchronized void look(MobEntity mob, Object part) {
        of(mob).look = part;
    }

    public static synchronized void movement(MobEntity mob, Object part) {
        of(mob).movement = part;
    }

    public static synchronized void jump(MobEntity mob, Object part) {
        of(mob).jump = part;
    }

    public static synchronized void visibility(MobEntity mob, Object part) {
        of(mob).visibility = part;
    }

    public static synchronized void body(MobEntity mob, Object part) {
        of(mob).body = part;
    }

    /** 1.2.5's {@code isAIEnabled()}: the mob's override, else false, as 1.2.5's own mobs before the AI. */
    public static boolean aiEnabled(MobEntity mob) {
        Method own = ENABLED.of(mob);
        return own != null && (Boolean) Overrides.call(own, mob);
    }

    public static boolean aiEnabledSuper(MobEntity mob) {
        return false;
    }

    /** Beta's mob tick asks for the AI tick: 1.2.5's for a mob with the AI enabled, else Beta's {@code aiTick}. */
    public static void aiTick(MobEntity mob) {
        if (!aiEnabled(mob)) {
            mob.aiTick();
            return;
        }
        Method own = SERVER_TICK.of(mob);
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
        Method own = AI_TICK.of(mob);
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
