package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.client.render.entity.MobRenderer;
import net.minecraft.client.render.model.Model;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.monster.MonsterEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;

/**
 * 1.2.5's entity and mob members a mod mob overrides and Beta never calls, which Dragon Mounts' dragon does: its
 * parts ({@code getParts}), which 1.2.5's world hands out beside an entity in a box; its death ({@code onDeathUpdate});
 * its own attack ({@code attackEntityAsMob}), which 1.2.5's AI asks; its steps' sound ({@code playStepSound}); and its
 * renderer's {@code renderModel}. Beta's chunk, mob tick, move and mob renderer ask here ({@code MountSites}, a patch
 * registered only with 1.2.5 mods); an entity that overrides none of them plays as Beta's.
 */
public final class Mounts {
    private static final Overrides PARTS = new Overrides("m_65445817");
    private static final Overrides SAME = new Overrides("m_01746265", Entity.class);
    private static final Overrides DEATH = new Overrides("m_61286311");
    private static final Overrides ATTACK = new Overrides("m_08818154", Entity.class);
    private static final Overrides STEP = new Overrides("m_04616312", int.class, int.class, int.class, int.class);
    private static final Overrides RENDER = new Overrides("m_94468904", MobEntity.class, float.class, float.class,
            float.class, float.class, float.class, float.class);

    private Mounts() {
    }

    /** 1.2.5's {@code getParts()}: the entity's override, else none. */
    public static Entity[] parts(Entity entity) {
        Method own = PARTS.of(entity);
        return own != null ? (Entity[]) Overrides.call(own, entity) : null;
    }

    public static Entity[] partsSuper(Entity entity) {
        return null;
    }

    /**
     * Beta's chunk adding {@code entity} to the entities in a box: its parts in the box come with it, as 1.2.5's
     * chunk adds them, except the one asking.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean added(List list, Object entity, Entity except, Box box) {
        list.add(entity);
        Entity[] parts = parts((Entity) entity);
        for (Entity part : parts == null ? new Entity[0] : parts) {
            if (part != except && part.shape.intersects(box)) {
                list.add(part);
            }
        }
        return true;
    }

    /** 1.2.5's {@code isEntityEqual(other)}: the entity's override (a part answers for its whole), else itself. */
    public static boolean same(Entity entity, Entity other) {
        Method own = SAME.of(entity);
        return own != null ? (Boolean) Overrides.call(own, entity, other) : entity == other;
    }

    public static boolean sameSuper(Entity entity, Entity other) {
        return entity == other;
    }

    /** Beta's mob tick with the mob dead: true when the mob's own {@code onDeathUpdate} ran in place of Beta's. */
    public static boolean dying(MobEntity mob) {
        Method own = DEATH.of(mob);
        if (own == null) {
            return false;
        }
        Overrides.call(own, mob);
        return true;
    }

    /** 1.2.5's {@code onDeathUpdate()} called by a mod: the mob's override, else Beta's death. */
    public static void death(MobEntity mob) {
        if (!dying(mob)) {
            deathSuper(mob);
        }
    }

    /** {@code super.onDeathUpdate()}: Beta's death, 20 ticks lying, then gone in a puff of smoke. */
    public static void deathSuper(MobEntity mob) {
        if (++mob.deathTicks <= 20) {
            return;
        }
        mob.beforeRemove();
        mob.remove();
        for (int puff = 0; puff < 20; puff++) {
            double vx = mob.random.nextGaussian() * 0.02;
            double vy = mob.random.nextGaussian() * 0.02;
            double vz = mob.random.nextGaussian() * 0.02;
            mob.world.addParticle("explode", mob.x + mob.random.nextFloat() * mob.width * 2 - mob.width,
                    mob.y + mob.random.nextFloat() * mob.height, mob.z + mob.random.nextFloat() * mob.width * 2
                    - mob.width, vx, vy, vz);
        }
    }

    /** 1.2.5's {@code attackEntityAsMob(target)}: the mob's override, else as 1.2.5's own. */
    public static boolean attack(MobEntity mob, Entity target) {
        Method own = ATTACK.of(mob);
        return own != null ? (Boolean) Overrides.call(own, mob, target) : attackSuper(mob, target);
    }

    /** A monster hits as hard as it is; any other mob does not. */
    public static boolean attackSuper(MobEntity mob, Entity target) {
        return mob instanceof MonsterEntity && target.takeDamage(mob, ((MonsterEntity) mob).attackDamage);
    }

    /** Beta's step sound in {@code move}: the entity's own {@code playStepSound}, else Beta's. */
    public static void step(World world, Entity entity, String sound, float volume, float pitch, int x, int y, int z,
            int block) {
        Method own = STEP.of(entity);
        if (own != null) {
            Overrides.call(own, entity, x, y, z, block);
        } else {
            world.playSound(entity, sound, volume, pitch);
        }
    }

    /** 1.2.5's {@code playStepSound(x, y, z, block)} called by a mod: the entity's override, else Beta's step. */
    public static void stepped(Entity entity, int x, int y, int z, int block) {
        Method own = STEP.of(entity);
        if (own != null) {
            Overrides.call(own, entity, x, y, z, block);
        } else {
            steppedSuper(entity, x, y, z, block);
        }
    }

    /** {@code super.playStepSound(...)}: Beta's step on the block, a snow layer's over it, none in a liquid. */
    public static void steppedSuper(Entity entity, int x, int y, int z, int block) {
        net.minecraft.block.Block__Sounds sounds = Block.BY_ID[block].sounds;
        if (entity.world.getBlock(x, y + 1, z) == Block.SNOW_LAYER.id) {
            sounds = Block.SNOW_LAYER.sounds;
        } else if (Block.BY_ID[block].material.isLiquid()) {
            return;
        }
        entity.world.playSound(entity, sounds.getStepping(), sounds.getVolume() * 0.15F, sounds.getPitch());
    }

    /** Beta's mob renderer drawing its model: the renderer's own {@code renderModel}, else Beta's drawing. */
    public static void rendered(Model model, float walk, float speed, float bob, float yaw, float pitch, float scale,
            MobRenderer renderer, MobEntity mob) {
        Method own = RENDER.of(renderer);
        if (own != null) {
            Overrides.call(own, renderer, mob, walk, speed, bob, yaw, pitch, scale);
        } else {
            model.render(walk, speed, bob, yaw, pitch, scale);
        }
    }

    /** 1.2.5's {@code renderModel(mob, ...)} called by a mod: the renderer's override, else its default. */
    public static void renderModel(MobRenderer renderer, MobEntity mob, float walk, float speed, float bob, float yaw,
            float pitch, float scale) {
        rendered(renderer.model, walk, speed, bob, yaw, pitch, scale, renderer, mob);
    }

    /** 1.2.5's default: the mob's skin bound, then the renderer's model drawn. */
    public static void renderModelSuper(MobRenderer renderer, MobEntity mob, float walk, float speed, float bob,
            float yaw, float pitch, float scale) {
        renderer.bindHttpTexture(mob.skin, mob.getTexture());
        EntityModels.render(renderer.model, mob, walk, speed, bob, yaw, pitch, scale);
    }
}
