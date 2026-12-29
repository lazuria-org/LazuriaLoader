package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.era.moves.GuestPace;
import lazuria.mods.bridge125.api.era.moves.Swirl;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * 1.2.5's status effects on Beta's mobs and players, which Beta lacks: what a 1.2.5 mod gives a mob
 * ({@code addPotionEffect}: Thaumcraft's taint seed poisons and confuses what stands by it as it bursts) runs as
 * 1.2.5's {@code EntityLiving} runs it. Each mob keeps its effects by id (a {@code HashMap}, as 1.2.5's
 * {@code activePotionsMap}, so they tick and save in 1.2.5's order); a second effect of an id combines with the
 * first; the undead take no regeneration or poison; each tick of the mob's base tick ticks each effect (the
 * translated 1.2.5 {@code PotionEffect.onUpdate}: poison's damage, regeneration's healing) and drops the ended
 * ones; and the mob saves and loads them as {@code ActiveEffects}. Speed and slowness change its walk
 * ({@code moves/Walk}). No effect shows on the screen, but its swirls are there ({@link Swirl}).
 */
public final class MobEffects {
    /** 1.2.5's {@code PotionEffect} and {@code Potion}, in intermediary names. */
    private static final String INSTANCE = "C_30281404";
    private static final String EFFECT = "C_26934808";
    private static final int SPEED = 1;
    private static final int SLOWNESS = 2;
    private static final int REGENERATION = 10;
    private static final int POISON = 19;
    private static final Map<MobEntity, Map<Integer, Object>> ACTIVE = new WeakHashMap<>();
    private static Method id;
    private static Method duration;
    private static Method amplifier;
    private static Method combine;
    private static Method tick;
    private static Constructor<?> make;

    private MobEffects() {
    }

    private static synchronized void bind() {
        if (tick != null) {
            return;
        }
        try {
            Class<?> type = Vanilla.type(INSTANCE);
            id = type.getMethod("m_18765928");
            duration = type.getMethod("m_58936292");
            amplifier = type.getMethod("m_93377630");
            combine = type.getMethod("m_45698176", type);
            make = type.getConstructor(int.class, int.class, int.class);
            tick = type.getMethod("m_40604870", MobEntity.class);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: PotionEffect", error);
        }
    }

    private static int of(Method getter, Object effect) {
        return (Integer) Overrides.call(getter, effect);
    }

    /** A {@code Potion}'s id. */
    private static int potion(Object potion) {
        try {
            return Vanilla.type(EFFECT).getField("f_00979005").getInt(potion);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: Potion.id", error);
        }
    }

    /** Whether the mob's 1.2.5 {@code getCreatureAttribute()} is {@code UNDEAD}. */
    private static boolean undead(MobEntity mob) {
        try {
            return Mobs.mobType(mob) == Vanilla.type("C_23060071").getField("f_29987592").get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: EnumCreatureAttribute.UNDEAD", error);
        }
    }

    /** 1.2.5's {@code addPotionEffect(effect)}: kept, or combined with the mob's effect of its id. */
    public static synchronized void addEffect(MobEntity mob, Object effect) {
        bind();
        int kind = of(id, effect);
        if ((kind == REGENERATION || kind == POISON) && undead(mob)) {
            return; // 1.2.5's isPotionApplicable
        }
        Map<Integer, Object> active = ACTIVE.computeIfAbsent(mob, m -> new HashMap<>());
        Object held = active.get(kind);
        if (held != null) {
            Overrides.call(combine, held, effect);
        } else {
            active.put(kind, effect);
        }
    }

    /** 1.2.5's {@code getActivePotionEffect(potion)}: the mob's effect of the potion's id, or none. */
    public static synchronized Object effect(MobEntity mob, Object potion) {
        Map<Integer, Object> active = ACTIVE.get(mob);
        return active == null ? null : active.get(potion(potion));
    }

    /** 1.2.5's {@code isPotionActive(potion)}. */
    public static synchronized boolean hasEffect(MobEntity mob, Object potion) {
        return effect(mob, potion) != null;
    }

    /** What the mob's speed and slowness make of its walk: 1.2.5's {@code getSpeedModifier()}, 1 without either. */
    public static float pace(MobEntity mob) {
        int[] paces = GuestPace.of(mob);
        return pace(paces[0], paces[1]);
    }

    /** The mob's levels of speed and slowness, 0 without. */
    public static synchronized int[] paces(MobEntity mob) {
        Map<Integer, Object> active = ACTIVE.isEmpty() ? null : ACTIVE.get(mob);
        return active == null ? new int[2] : new int[] {level(active.get(SPEED)), level(active.get(SLOWNESS))};
    }

    private static int level(Object effect) {
        return effect == null ? 0 : of(amplifier, effect) + 1;
    }

    /** A fifth more for each level of speed, then 15% less for each of slowness: past the sixth it walks backwards. */
    public static float pace(int speed, int slowness) {
        return (1 + 0.2F * speed) * (1 - 0.15F * slowness);
    }

    /** 1.2.5's {@code removePotionEffect(id)}. */
    public static synchronized void removeEffect(MobEntity mob, int kind) {
        Map<Integer, Object> active = ACTIVE.get(mob);
        if (active != null) {
            active.remove(kind);
        }
    }

    /** 1.2.5's {@code clearActivePotions()}. */
    public static synchronized void clearEffects(MobEntity mob) {
        ACTIVE.remove(mob);
    }

    /** 1.2.5's {@code updatePotionEffects()}, at the end of the mob's base tick: each effect ticks, ended ones go. */
    public static void tick(MobEntity mob) {
        run(mob);
        if (mob instanceof PlayerEntity) {
            GuestPace.tell((PlayerEntity) mob);
        }
    }

    private static void run(MobEntity mob) {
        Object[] effects;
        synchronized (MobEffects.class) {
            Map<Integer, Object> active = ACTIVE.get(mob);
            if (active == null || active.isEmpty()) {
                return;
            }
            effects = active.values().toArray();
        }
        for (Object effect : effects) { // an effect's tick may hurt the mob, and its death clear them
            if (!(Boolean) Overrides.call(tick, effect, mob)) {
                synchronized (MobEffects.class) {
                    Map<Integer, Object> active = ACTIVE.get(mob);
                    if (active != null && active.get(of(id, effect)) == effect) {
                        active.remove(of(id, effect));
                    }
                }
            }
        }
        boolean left;
        synchronized (MobEffects.class) {
            Map<Integer, Object> active = ACTIVE.get(mob);
            left = active != null && !active.isEmpty();
        }
        if (left && mob.random.nextBoolean()) {
            Swirl.from(mob);
        }
    }

    /** The mob's save: {@code ActiveEffects} when it has any, as 1.2.5's {@code EntityLiving} writes them. */
    static synchronized void written(MobEntity mob, NbtCompound nbt) {
        Map<Integer, Object> active = ACTIVE.get(mob);
        if (active == null || active.isEmpty()) {
            return;
        }
        NbtList list = new NbtList();
        for (Iterator<Object> it = active.values().iterator(); it.hasNext();) {
            Object effect = it.next();
            NbtCompound one = new NbtCompound();
            one.putByte("Id", (byte) of(id, effect));
            one.putByte("Amplifier", (byte) of(amplifier, effect));
            one.putInt("Duration", of(duration, effect));
            list.addElement(one);
        }
        nbt.put("ActiveEffects", list);
    }

    /** The mob's load: its {@code ActiveEffects}. */
    static synchronized void read(MobEntity mob, NbtCompound nbt) {
        if (!nbt.contains("ActiveEffects")) {
            return;
        }
        bind();
        NbtList list = nbt.getList("ActiveEffects");
        Map<Integer, Object> active = ACTIVE.computeIfAbsent(mob, m -> new HashMap<>());
        for (int i = 0; i < list.size(); i++) {
            NbtCompound one = (NbtCompound) list.get(i);
            int kind = one.getByte("Id");
            try {
                active.put(kind, make.newInstance(kind, one.getInt("Duration"), (int) one.getByte("Amplifier")));
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: PotionEffect", error);
            }
        }
    }
}
