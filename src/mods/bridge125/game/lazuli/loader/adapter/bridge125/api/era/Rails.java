package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.block.Block;
import net.minecraft.block.RailBlock;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

/**
 * Forge 1.2.5's rails: any block of the rail class is a rail (Forge's {@code isRailBlock}, which Beta's
 * patched {@code RailBlock.isRail} answers), and a rail's hooks for carts and for its own shape
 * ({@code getBasicRailMetadata}, {@code getRailMaxSpeed}, {@code onMinecartPass}, {@code isFlexibleRail},
 * {@code canMakeSlopes}, {@code hasPowerBit}): a mod rail's override, else Forge's default, which is
 * what Beta's rails do.
 */
public final class Rails {
    private static final Overrides SHAPE = new Overrides("getBasicRailMetadata", WorldView.class,
            MinecartEntity.class, int.class, int.class, int.class);
    private static final Overrides SPEED = new Overrides("getRailMaxSpeed", World.class, MinecartEntity.class,
            int.class, int.class, int.class);
    private static final Overrides PASS = new Overrides("onMinecartPass", World.class, MinecartEntity.class,
            int.class, int.class, int.class);
    private static final Overrides FLEXIBLE = new Overrides("isFlexibleRail", World.class, int.class, int.class,
            int.class);
    private static final Overrides SLOPES = new Overrides("canMakeSlopes", World.class, int.class, int.class,
            int.class);
    private static final Overrides POWER = new Overrides("hasPowerBit", World.class, int.class, int.class,
            int.class);

    private Rails() {
    }

    /** Whether a block id is a rail: a block of Beta's rail class, as Forge 1.2.5 tests it. */
    public static boolean isRail(int id) {
        return id > 0 && id < Block.BY_ID.length && Block.BY_ID[id] instanceof RailBlock;
    }

    public static boolean isRail(World world, int x, int y, int z) {
        return isRail(world.getBlock(x, y, z));
    }

    /**
     * The rail shape a cart or a rail's update reads at a place: a mod rail's
     * {@code getBasicRailMetadata}, else the metadata, as Beta reads it (Beta masks a straight rail's
     * power bit after).
     */
    public static int shape(World world, int x, int y, int z, MinecartEntity cart) {
        Block block = Block.BY_ID[world.getBlock(x, y, z)];
        Method own = block instanceof RailBlock ? SHAPE.of(block) : null;
        return own != null ? (Integer) Overrides.call(own, block, world, cart, x, y, z)
                : world.getBlockMetadata(x, y, z);
    }

    /** Beta's test of a straight-only rail where the shape is masked: false once a mod rail gave its shape. */
    public static boolean masks(RailBlock rail) {
        return rail.isAlwaysStraight() && SHAPE.of(rail) == null;
    }

    /** Whether a rail keeps straight, for its own shape update: not Forge's {@code isFlexibleRail}. */
    public static boolean straight(RailBlock rail, World world, int x, int y, int z) {
        return !isFlexibleRail(rail, world, x, y, z);
    }

    /** A rail's slope test toward a place above: false where the rail at its own place cannot make slopes. */
    public static boolean slope(World world, int x, int y, int z, int rx, int ry, int rz) {
        Block own = Block.BY_ID[world.getBlock(rx, ry, rz)];
        return isRail(world, x, y, z) && (!(own instanceof RailBlock)
                || canMakeSlopes((RailBlock) own, world, rx, ry, rz));
    }

    public static int getBasicRailMetadata(RailBlock rail, WorldView world, MinecartEntity cart, int x, int y,
            int z) {
        Method own = SHAPE.of(rail);
        return own != null ? (Integer) Overrides.call(own, rail, world, cart, x, y, z)
                : getBasicRailMetadataSuper(rail, world, cart, x, y, z);
    }

    public static int getBasicRailMetadataSuper(RailBlock rail, WorldView world, MinecartEntity cart, int x, int y,
            int z) {
        int metadata = world.getBlockMetadata(x, y, z);
        return rail.isAlwaysStraight() ? metadata & 7 : metadata;
    }

    public static float getRailMaxSpeed(RailBlock rail, World world, MinecartEntity cart, int x, int y, int z) {
        Method own = SPEED.of(rail);
        return own != null ? (Float) Overrides.call(own, rail, world, cart, x, y, z) : 0.4F;
    }

    public static float getRailMaxSpeedSuper(RailBlock rail, World world, MinecartEntity cart, int x, int y, int z) {
        return 0.4F;
    }

    public static void onMinecartPass(RailBlock rail, World world, MinecartEntity cart, int x, int y, int z) {
        Method own = PASS.of(rail);
        if (own != null) {
            Overrides.call(own, rail, world, cart, x, y, z);
        }
    }

    public static void onMinecartPassSuper(RailBlock rail, World world, MinecartEntity cart, int x, int y, int z) {
        // Forge's rail does nothing when a cart passes
    }

    public static boolean isFlexibleRail(RailBlock rail, World world, int x, int y, int z) {
        Method own = FLEXIBLE.of(rail);
        return own != null ? (Boolean) Overrides.call(own, rail, world, x, y, z) : !rail.isAlwaysStraight();
    }

    public static boolean isFlexibleRailSuper(RailBlock rail, World world, int x, int y, int z) {
        return !rail.isAlwaysStraight();
    }

    public static boolean canMakeSlopes(RailBlock rail, World world, int x, int y, int z) {
        Method own = SLOPES.of(rail);
        return own == null || (Boolean) Overrides.call(own, rail, world, x, y, z);
    }

    public static boolean canMakeSlopesSuper(RailBlock rail, World world, int x, int y, int z) {
        return true;
    }

    public static boolean hasPowerBit(RailBlock rail, World world, int x, int y, int z) {
        Method own = POWER.of(rail);
        return own != null ? (Boolean) Overrides.call(own, rail, world, x, y, z) : rail.isAlwaysStraight();
    }

    public static boolean hasPowerBitSuper(RailBlock rail, World world, int x, int y, int z) {
        return rail.isAlwaysStraight();
    }
}
