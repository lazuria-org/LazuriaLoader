package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.dimension.Dimension;

/**
 * 1.2.5's world members about its sky and surroundings that Beta's world lacks: the moon's phase, where snow may fall,
 * the player a mob would attack, the village collection and whether a dimension is a surface world.
 */
public final class Skies {
    /** One moon phase a day, eight in all, as 1.2.5 counts them from the world's time. */
    private static final long DAY = 24000L;
    private static final int PHASES = 8;
    private static final Overrides NATURAL = new Overrides("m_30674582");
    private static final Map<World, Object> VILLAGES = new WeakHashMap<>();

    private Skies() {
    }

    /** 1.2.5's {@code getMoonPhase(partial)}: the day's number among the eight phases. */
    public static int moonPhase(World world, float partial) {
        return (int) (world.getTime() / DAY % PHASES);
    }

    /**
     * 1.2.5's {@code canSnowAt(x, y, z)}: a snowy biome's empty place, dark enough by block light, where a snow layer
     * would stand.
     */
    public static boolean canSnowFall(World world, int x, int y, int z) {
        Biome biome = world.getBiomeSource().getBiome(x, z);
        if (biome == null || !biome.isSnowy() || y < 0 || y >= 128) {
            return false;
        }
        return world.getBlock(x, y, z) == 0 && world.getLight(LightType.BLOCK, x, y, z) < 10
                && Block.SNOW_LAYER.canBePlaced(world, x, y, z);
    }

    /**
     * 1.2.5's {@code getClosestVulnerablePlayerToEntity(entity, distance)}: the nearest player within the distance; a
     * sneaking player is seen only within four fifths of it.
     */
    public static PlayerEntity nearestPlayerToAttack(World world, Entity entity, double distance) {
        PlayerEntity nearest = null;
        double best = -1.0;
        for (Object each : world.players) {
            PlayerEntity player = (PlayerEntity) each;
            double reach = player.isSneaking() ? distance * 0.8 : distance;
            double squared = player.squaredDistanceTo(entity.x, entity.y, entity.z);
            if ((distance < 0.0 || squared < reach * reach) && (best < 0.0 || squared < best)) {
                best = squared;
                nearest = player;
            }
        }
        return nearest;
    }

    /**
     * 1.2.5's {@code villageCollectionObj}: one per world, translated from the player's 1.2.5 JAR. Beta's world never
     * ticks it and has no villages, so it stays empty.
     */
    public static synchronized Object villages(World world) {
        Object villages = VILLAGES.get(world);
        if (villages == null) {
            try {
                villages = Vanilla.type("C_54284556").getConstructor(World.class).newInstance(world);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("1.2.5 bridge: the village collection", error);
            }
            VILLAGES.put(world, villages);
        }
        return villages;
    }

    /** 1.2.5's {@code WorldProvider.isSurfaceWorld()}: a mod dimension's override, else true but for the Nether and sky. */
    public static boolean isNatural(Dimension dimension) {
        Method own = NATURAL.of(dimension);
        return own != null ? (Boolean) Overrides.call(own, dimension) : isNaturalSuper(dimension);
    }

    public static boolean isNaturalSuper(Dimension dimension) {
        return !(dimension instanceof net.minecraft.world.dimension.NetherDimension)
                && !(dimension instanceof net.minecraft.world.dimension.SkyDimension);
    }

    /**
     * 1.2.5's {@code findNearestEntityWithinAABB(type, box, entity)}: of the entities of that type within the box, the
     * nearest to the entity, other than it.
     */
    public static Entity nearestEntity(World world, Class<?> type, net.minecraft.util.math.Box box, Entity entity) {
        Entity nearest = null;
        double best = Double.MAX_VALUE;
        for (Object each : world.getEntitiesOfType(type, box)) {
            Entity other = (Entity) each;
            double squared = entity.squaredDistanceTo(other);
            if (other != entity && squared <= best) {
                best = squared;
                nearest = other;
            }
        }
        return nearest;
    }

    /**
     * 1.2.5's {@code World.getPathEntityToEntity} with its door, wood-door, water and drop flags (a mob's path
     * navigation asks it): Beta's path to the entity within the range; Beta's path finder has no such flags.
     */
    public static net.minecraft.entity.ai.pathing.Path pathTo(World world, Entity from, Entity to, float range,
            boolean doors, boolean closedDoors, boolean water, boolean swim) {
        return world.findPath(from, to, range);
    }

    /** 1.2.5's {@code World.getEntityPathToXYZ} with the same flags: Beta's path to the place. */
    public static net.minecraft.entity.ai.pathing.Path pathToPlace(World world, Entity from, int x, int y, int z,
            float range, boolean doors, boolean closedDoors, boolean water, boolean swim) {
        return world.findPath(from, x, y, z, range);
    }
}
