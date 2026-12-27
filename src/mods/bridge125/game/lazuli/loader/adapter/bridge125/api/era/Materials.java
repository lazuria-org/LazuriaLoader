package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.hooks.b173.Access;
import net.minecraft.block.material.Material;

/**
 * The material setters 1.2.5 builds its materials with ({@code Material.REPLACEABLE_PLANT} for its
 * vines), which Beta also has but keeps private: a material a holder builds out of the player's
 * 1.2.5 JAR reaches them through the loader's accessors. {@code ...Super} is the same call, as the
 * 1.2.5 class makes it with {@code invokespecial}.
 */
public final class Materials {
    private Materials() {
    }

    public static Material translucent(Material material) {
        return (Material) Access.material_translucent(material);
    }

    public static Material translucentSuper(Material material) {
        return translucent(material);
    }

    public static Material flammable(Material material) {
        return (Material) Access.material_flammable(material);
    }

    public static Material flammableSuper(Material material) {
        return flammable(material);
    }

    public static Material requiresTool(Material material) {
        return (Material) Access.material_requires_tool(material);
    }

    public static Material requiresToolSuper(Material material) {
        return requiresTool(material);
    }

    /** The material of the 1.2.5 fence being built ({@link #taking}), until Beta's constructor ran ({@link #fenced}). */
    private static final ThreadLocal<Material> FENCE = new ThreadLocal<>();

    /**
     * 1.2.5's {@code BlockFence(id, sprite, material)}: Beta's fence takes no material (its fences are wooden), so
     * the material is kept until the fence is built, then set on it.
     */
    public static void taking(Material material) {
        FENCE.set(material);
    }

    public static void fenced(Object block) {
        Material material = FENCE.get();
        FENCE.remove();
        for (java.lang.reflect.Field field : net.minecraft.block.Block.class.getDeclaredFields()) {
            if (field.getType() == Material.class && material != null) {
                try {
                    field.setAccessible(true);
                    field.set(block, material);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException("1.2.5 bridge: the fence's material", error);
                }
            }
        }
    }

    /**
     * Forge's {@code Block.setBurnProperties(id, encouragement, flammability)}: Beta's fire's own table of
     * how readily fire spreads to the block and burns it away, which its {@code setFlammable} fills.
     */
    public static void setBurn(int id, int encouragement, int flammability) {
        Access.fire_flammable(net.minecraft.block.Block.FIRE, id, encouragement, flammability);
    }
}
