package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.era.damage.Causes;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.SkeletonEntity;
import net.minecraft.entity.mob.monster.ZombieEntity;
import net.minecraft.world.World;

/**
 * 1.2.5's mob members Beta keeps under another shape: damage by a {@code DamageSource} (translated
 * from the player's 1.2.5 JAR), health, the undead, a teleport, and whether a block lets a mob walk
 * through it. Status effects (potions) Beta has no form of: adding one stops the game, naming it.
 * A mod entity's override of a 1.2.5 method keeps the method's intermediary name.
 */
public final class Mobs {
    /** 1.2.5's {@code Entity.attackEntityFrom(DamageSource, int)}, as a mod entity overrides it. */
    private static final String TAKE_DAMAGE = "m_40469716";
    /** {@code DamageSource.getEntity()}: the entity that attacks, the shooter of a projectile. */
    private static final String ATTACKER = "m_24947399";
    /** 1.2.5's {@code Block.getBlocksMovement(world, x, y, z)}: true where a mob may walk through. */
    private static final String WALK_THROUGH = "m_93785535";
    private static final Overrides WALKS = new Overrides(WALK_THROUGH, net.minecraft.world.WorldView.class,
            int.class, int.class, int.class);
    /** 1.2.5's {@code EntityLiving.getMaxHealth()}, as a mod mob overrides it. */
    private static final Overrides MAX_HEALTH = new Overrides("m_42484344");
    private static Overrides damages;
    private static Method attacker;

    private Mobs() {
    }

    /**
     * 1.2.5's {@code attackEntityFrom(source, amount)}: a mod entity's own override gets the source;
     * else Beta's damage, by the source's attacker (none for a fall, fire or a potion, as Beta's).
     */
    public static boolean takeDamage(Entity entity, Object source, int amount) {
        Method own = damages().of(entity);
        if (own != null) {
            return (Boolean) Overrides.call(own, entity, source, amount);
        }
        Causes.SOURCE.set(source); // the cause a Forge special armor is told of (Armors)
        try {
            return entity.takeDamage((Entity) Overrides.call(attacker, source), amount);
        } finally {
            Causes.SOURCE.remove();
        }
    }

    /** The entity whose damage goes on to its game parent's ({@link #takeDamageSuper}), on this thread. */
    private static final ThreadLocal<Object> PASSING = new ThreadLocal<>();
    /**
     * The mob whose death goes on to its game parent's ({@link #dieSuper}). A mark of its own: Beta lets a mob die within its
     * damage, and one whose damage was passed on so died without its own death code (Thaumcraft's slime never burst).
     */
    private static final ThreadLocal<Object> DYING = new ThreadLocal<>();

    /**
     * A mod entity's {@code super.attackEntityFrom(source, amount)} reaching the game: Beta's damage by the source's
     * attacker, with the entity marked so that the Beta method the loader added to its class goes on to the game
     * parent's ({@code DamageOverrides}) instead of the mod's override again.
     */
    public static boolean takeDamageSuper(Entity entity, Object source, int amount) {
        damages();
        Object before = PASSING.get();
        Object named = Causes.SOURCE.get();
        PASSING.set(entity);
        Causes.SOURCE.set(source);
        try {
            return entity.takeDamage((Entity) Overrides.call(attacker, source), amount);
        } finally {
            PASSING.set(before);
            Causes.SOURCE.set(named);
        }
    }

    /**
     * A mod mob's {@code super.onDeath(source)} reaching the game: Beta's death by the source's attacker, with the mob
     * marked so that the Beta method the loader added to its class goes on to the game parent's ({@code DamageOverrides}).
     */
    public static void die(MobEntity mob, Object source) {
        damages();
        mob.die((Entity) Overrides.call(attacker, source));
    }

    public static void dieSuper(MobEntity mob, Object source) {
        damages();
        Object before = DYING.get();
        DYING.set(mob);
        try {
            mob.die((Entity) Overrides.call(attacker, source));
        } finally {
            DYING.set(before);
        }
    }

    /** Whether the entity's damage goes on to its game parent's now ({@link #takeDamageSuper}). */
    public static boolean passing(Object entity) {
        return PASSING.get() == entity;
    }

    /** Whether the mob's death goes on to its game parent's now ({@link #dieSuper}). */
    public static boolean dying(Object mob) {
        return DYING.get() == mob;
    }

    /**
     * The 1.2.5 damage source of Beta's damage by {@code attacker}: the source a 1.2.5 call named, else a player's
     * or a mob's attack, else 1.2.5's generic damage (Beta's falls, fire, cactus and drowning have no attacker).
     */
    public static Object source(Entity attacker) {
        Object named = Causes.SOURCE.get();
        if (named != null) {
            return named;
        }
        Class<?> type = Vanilla.type("C_83334639");
        try {
            if (attacker instanceof net.minecraft.entity.mob.player.PlayerEntity) {
                return type.getMethod("m_67181721", net.minecraft.entity.mob.player.PlayerEntity.class)
                        .invoke(null, attacker);
            } else if (attacker instanceof MobEntity) {
                return type.getMethod("m_08091808", MobEntity.class).invoke(null, attacker);
            }
            return type.getField("f_38698910").get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: DamageSource of " + attacker, error);
        }
    }

    private static synchronized Overrides damages() {
        if (damages == null) {
            Class<?> type = Vanilla.type("C_83334639");
            try {
                attacker = type.getMethod(ATTACKER);
            } catch (NoSuchMethodException error) {
                throw new IllegalStateException("1.2.5 bridge: DamageSource.getEntity", error);
            }
            damages = new Overrides(TAKE_DAMAGE, type, int.class);
        }
        return damages;
    }

    /** 1.2.5's {@code getHealth()}: Beta's health field. */
    public static int health(MobEntity mob) {
        return mob.health;
    }

    /**
     * 1.2.5's {@code getMaxHealth()}: a mod mob's own override; else 20, the most health Beta lets any of
     * its mobs heal to. Beta's {@code heal} stops there ({@code MobSites}).
     */
    public static int maxHealth(MobEntity mob) {
        Method own = MAX_HEALTH.of(mob);
        return own != null ? (Integer) Overrides.call(own, mob) : 20;
    }

    /**
     * A mod mob was built (the bridge's call right after its game parent's constructor): a mob whose class
     * answers {@code getMaxHealth()} starts with that health, as 1.2.5's {@code EntityLiving} starts it.
     */
    public static void startHealth(MobEntity mob) {
        Method own = MAX_HEALTH.of(mob);
        if (own != null) {
            mob.health = (Integer) Overrides.call(own, mob);
        }
        MobAi.start(mob); // the rest of the 1.2.5 parent's constructor: its AI tasks
    }

    public static int maxHealthSuper(MobEntity mob) {
        return 20;
    }

    /** 1.2.5's {@code isEntityUndead()}: zombies (pigmen too) and skeletons, the undead Beta has. */
    public static boolean undead(MobEntity mob) {
        return mob instanceof ZombieEntity || mob instanceof SkeletonEntity;
    }

    public static boolean undeadSuper(MobEntity mob) {
        return undead(mob);
    }

    private static final Overrides MOB_TYPE = new Overrides("m_21719049");

    /**
     * 1.2.5's {@code getCreatureAttribute()}, which its smite and bane of arthropods ask: a mod mob's own answer, else
     * undead for Beta's undead, arthropod for its spiders, else undefined (1.2.5's {@code EnumCreatureAttribute}).
     */
    public static Enum<?> mobType(MobEntity mob) {
        Method own = MOB_TYPE.of(mob);
        return own != null ? (Enum<?>) Overrides.call(own, mob) : mobTypeSuper(mob);
    }

    public static Enum<?> mobTypeSuper(MobEntity mob) {
        String kind = undead(mob) ? "f_29987592" : mob instanceof net.minecraft.entity.mob.monster.SpiderEntity
                ? "f_76500927" : "f_05998101";
        try {
            return (Enum<?>) Vanilla.type("C_23060071").getField(kind).get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: EnumCreatureAttribute." + kind, error);
        }
    }

    private static final Overrides SPAWN_LIGHT = new Overrides("m_90747592");

    /** Whether the mob has an answer of its own to 1.2.5's {@code isValidLightLevel()} ({@code SpawnSites}). */
    public static boolean answersLight(Object mob) {
        return SPAWN_LIGHT.declared(mob) != null;
    }

    /** That answer: whether the light where the mob is suits it, so that it may spawn there. */
    public static boolean spawnLight(Object mob) {
        return (Boolean) Overrides.call(SPAWN_LIGHT.declared(mob), mob);
    }

    private static final Overrides LADDER = new Overrides("isLadder", World.class, int.class, int.class, int.class);

    /** The block a mob climbs at: Beta's ladder where a mod block's Forge {@code isLadder} says so, else the block. */
    public static int ladder(World world, int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        Method own = block == null ? null : LADDER.of(block);
        return own != null && (Boolean) Overrides.call(own, block, world, x, y, z) ? Block.LADDER.id : id;
    }

    /** 1.2.5's {@code isChild()}: Beta's mobs are never young. */
    public static boolean isBaby(MobEntity mob) {
        return false;
    }

    /** 1.2.5's {@code getGrowingAge()} of an animal: 0, grown and ready, as Beta's animals always are. */
    public static int growingAge(net.minecraft.entity.mob.animal.AnimalEntity animal) {
        return 0;
    }

    /** 1.2.5's {@code setEntityHealth(health)}: the health, at most the mob's most. */
    public static void setHealth(MobEntity mob, int health) {
        mob.health = Math.min(health, maxHealth(mob));
    }

    /** 1.2.5's {@code Entity.setFire(seconds)}: burns at least that long, in ticks of Beta's fire timer. */
    public static void setOnFireFor(Entity entity, int seconds) {
        entity.onFireTimer = Math.max(entity.onFireTimer, seconds * 20);
    }

    /** 1.2.5's {@code Entity.extinguish()}: Beta's fire timer runs out. */
    public static void extinguish(Entity entity) {
        entity.onFireTimer = 0;
    }

    /** 1.2.5's {@code Entity.getAir()}, {@code setAir(air)}: Beta's breath. */
    public static int breath(Entity entity) {
        return entity.breath;
    }

    public static void breath(Entity entity, int air) {
        entity.breath = air;
    }

    /** 1.2.5's {@code Entity.isSprinting()}: Beta has no sprinting, so no entity sprints. */
    public static boolean sprinting(Entity entity) {
        return false;
    }

    /** 1.2.5's {@code Entity.setSprinting(on)}: Beta has no sprinting, so nothing changes. */
    public static void sprinting(Entity entity, boolean on) {
    }

    /** 1.2.5's {@code onFinishedPotionEffect(effect)}: nothing (an ended effect leaves {@link MobEffects} only). */
    public static void effectEnded(MobEntity mob, Object effect) {
    }

    public static void effectEndedSuper(MobEntity mob, Object effect) {
    }

    private static final java.util.Map<MobEntity, Float> AIR_SPEED = new java.util.WeakHashMap<>();

    /**
     * 1.2.5's {@code jumpMovementFactor} ({@code speedInAir}): kept per mob, 0.02 until a mod sets it, as 1.2.5
     * starts it. Beta's movement in the air takes its own 0.02, so a mod's change is kept but moves no mob.
     */
    public static synchronized float airSpeed(MobEntity mob) {
        Float speed = AIR_SPEED.get(mob);
        return speed == null ? 0.02F : speed;
    }

    public static synchronized void airSpeed(MobEntity mob, float speed) {
        AIR_SPEED.put(mob, speed);
    }

    /** 1.2.5's {@code setPositionAndUpdate(x, y, z)}: the mob moves there, keeping where it looks. */
    public static void teleport(MobEntity mob, double x, double y, double z) {
        mob.setPositionAndAngles(x, y, z, mob.yaw, mob.pitch);
    }

    /**
     * Beta's path finder's test of a block's material: a block whose class answers 1.2.5's
     * {@code getBlocksMovement} decides there (an open fence gate lets a mob through); else the
     * material, as Beta tests it. Single player paths through the client's world.
     */
    public static boolean blocked(Material material, int x, int y, int z, int id) {
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        Method own = block == null ? null : WALKS.of(block);
        World world = ModLoader.getMinecraftInstance() == null ? null : ModLoader.getMinecraftInstance().world;
        if (own == null || world == null) {
            return material.blocksMovement();
        }
        return !(Boolean) Overrides.call(own, block, world, x, y, z);
    }

    private static final Overrides ARMOR = new Overrides("m_75145386");
    private static final java.util.Map<MobEntity, Integer> SPILL = new java.util.WeakHashMap<>();

    /**
     * A mod mob's 1.2.5 armor ({@code getTotalArmorValue()}, its override) taken off the damage Beta applies to it
     * ({@code OverrideAdapters} gives such a mob Beta's {@code applyDamage}, calling here first): out of 25, as Beta's
     * player's armor, the remainder carried to the next hit. A damage source that bypasses armor is taken whole.
     */
    public static synchronized int armored(MobEntity mob, int amount) {
        Method own = ARMOR.of(mob);
        Object source = Causes.SOURCE.get();
        if (own == null || source != null && bypasses(source)) {
            return amount;
        }
        int armor = (Integer) Overrides.call(own, mob);
        Integer spill = SPILL.get(mob);
        int scaled = amount * (25 - armor) + (spill == null ? 0 : spill);
        SPILL.put(mob, scaled % 25);
        return scaled / 25;
    }

    private static boolean bypasses(Object source) {
        try {
            return (Boolean) source.getClass().getMethod("m_80167528").invoke(source);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: " + source, error);
        }
    }

    /** 1.2.5's {@code getTotalArmorValue()}: a mob's override, a player's worn armor, else none. */
    public static int armorProtection(MobEntity mob) {
        Method own = ARMOR.of(mob);
        if (own != null) {
            return (Integer) Overrides.call(own, mob);
        }
        return armorProtectionSuper(mob);
    }

    public static int armorProtectionSuper(MobEntity mob) {
        return mob instanceof net.minecraft.entity.mob.player.PlayerEntity
                ? ((net.minecraft.entity.mob.player.PlayerEntity) mob).inventory.getArmorProtection() : 0;
    }

    private static final java.util.Map<MobEntity, Float> MOVE_SPEED = new java.util.WeakHashMap<>();

    /** 1.2.5's {@code moveSpeed}: 0.7 until a mod sets it, kept per mob; Beta's mobs move by their own. */
    public static synchronized float moveSpeed(MobEntity mob) {
        Float speed = MOVE_SPEED.get(mob);
        return speed == null ? 0.7F : speed;
    }

    public static synchronized void moveSpeed(MobEntity mob, float speed) {
        MOVE_SPEED.put(mob, speed);
    }
}
