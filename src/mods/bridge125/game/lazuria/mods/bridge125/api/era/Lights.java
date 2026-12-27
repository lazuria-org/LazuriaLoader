package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import lazuria.mods.bridge125.api.ModLoader;
import net.minecraft.block.Block;
import net.minecraft.world.LightType;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;

/**
 * 1.2.5's light values on Beta, which has no light map: Beta draws a place's light into the vertex
 * colour, from its light level (sky light less the world's darkness, or block light, whichever is
 * more) through the dimension's brightness table. A 1.2.5 packed light value ({@code sky << 20 |
 * block << 4}) made here carries that Beta level in both halves, so averaging such values (smooth
 * lighting) keeps working, and {@link #factor} turns one back into the colour factor Beta would
 * draw with ({@link Tesselators}). Forge's {@code getLightValue(world, x, y, z)} is a block's light
 * at a place, which Beta's light updates ask while 1.2.5 mods are installed (the loader's
 * {@code LightSites}).
 */
public final class Lights {
    private static final Overrides LIGHT_VALUE = new Overrides("getLightValue", WorldView.class, int.class, int.class,
            int.class);

    private Lights() {
    }

    /** 1.2.5's {@code getLightBrightnessForSkyBlocks(x, y, z, least)}: Beta's level there, at least {@code least}. */
    public static int color(WorldView view, int x, int y, int z, int least) {
        java.lang.reflect.Method own = COLOR.of(view); // a mod's own view of the world (RedPower's moving frames)
        if (own != null) {
            return (Integer) Overrides.call(own, view, x, y, z, least);
        }
        World world = view instanceof World ? (World) view : client();
        int level = world == null ? 15 : Math.max(world.getRawBrightness(x, y, z), least);
        return level << 20 | level << 4;
    }

    /** 1.2.5's {@code getMixedBrightnessForBlock}: the level there, at least the block's own light. */
    public static int blockColor(Block block, WorldView view, int x, int y, int z) {
        return color(view, x, y, z, Block.LIGHT[block.id]);
    }

    public static int blockColorSuper(Block block, WorldView view, int x, int y, int z) {
        return blockColor(block, view, x, y, z);
    }

    /** 1.2.5's {@code getAmbientOcclusionLightValue}: 0.2 beside a solid block, else 1. */
    public static float ambient(Block block, WorldView view, int x, int y, int z) {
        return view.isSolidBlock(x, y, z) ? 0.2F : 1.0F;
    }

    public static float ambientSuper(Block block, WorldView view, int x, int y, int z) {
        return ambient(block, view, x, y, z);
    }

    /**
     * The colour factor of a packed light value: the brightness table of the client's world at the
     * brighter half's level, between two levels for an averaged value; 1 without a world.
     */
    public static float factor(int packed) {
        World world = client();
        if (world == null) {
            return 1.0F;
        }
        float level = level(packed);
        float[] table = world.dimension.brightnessTable;
        int low = (int) level;
        int high = Math.min(15, low + 1);
        return table[low] + (table[high] - table[low]) * (level - low);
    }

    /** The light level of a packed value's brighter half: each half is 16 times its level, a mean of several between. */
    static float level(int packed) {
        return Math.min(15.0F, Math.max(packed & 0xFF, packed >> 16 & 0xFF) / 16.0F);
    }

    /** Forge's {@code getLightValue(world, x, y, z)}: the block's override, else its light. */
    public static int lightValue(Block block, WorldView view, int x, int y, int z) {
        Method own = LIGHT_VALUE.of(block);
        return own != null ? (Integer) Overrides.call(own, block, view, x, y, z) : Block.LIGHT[block.id];
    }

    public static int lightValueSuper(Block block, WorldView view, int x, int y, int z) {
        return Block.LIGHT[block.id];
    }

    /**
     * Beta's light update reading a block's light ({@code Block.LIGHT[id]}): a block whose class
     * answers Forge's {@code getLightValue} gives its light at the place, as Forge's light updates ask.
     */
    public static int emission(int[] light, int id, World world, int x, int y, int z) {
        Block block = id > 0 && id < Block.BY_ID.length ? Block.BY_ID[id] : null;
        Method own = block == null ? null : LIGHT_VALUE.of(block);
        return own == null ? light[id] : (Integer) Overrides.call(own, block, world, x, y, z);
    }

    /** 1.2.5's {@code updateAllLightTypes(x, y, z)}: Beta's sky (where the world has one) and block light. */
    public static void checkLight(World world, int x, int y, int z) {
        if (!world.dimension.noSky) {
            world.updateLight(LightType.SKY, x, y, z, x, y, z);
        }
        world.updateLight(LightType.BLOCK, x, y, z, x, y, z);
    }

    /** 1.2.5's {@code World.updateLightByType(type, x, y, z)}: Beta's update of that light at the place. */
    public static void updateLight(World world, LightType type, int x, int y, int z) {
        if (type != LightType.SKY || !world.dimension.noSky) {
            world.updateLight(type, x, y, z, x, y, z);
        }
    }

    /** 1.2.5's {@code getHeight()}: Beta's worlds are 128 blocks high. */
    public static int height(WorldView view) {
        java.lang.reflect.Method own = HEIGHT.of(view);
        return own != null ? (Integer) Overrides.call(own, view) : 128;
    }

    /** 1.2.5's {@code IBlockAccess.getLightBrightnessForSkyBlocks} and {@code getHeight} as a mod's own access answers. */
    private static final Overrides COLOR = new Overrides("m_72193523", int.class, int.class, int.class, int.class);
    private static final Overrides HEIGHT = new Overrides("m_98920689");

    private static World client() {
        return ModLoader.getMinecraftInstance() == null ? null : ModLoader.getMinecraftInstance().world;
    }
}
