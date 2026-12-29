package lazuria.mods.bridge125.api.era.digs;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;

/**
 * What a pack's own Forge for Beta knows of its mods' tools and blocks. The tables are private to that Forge.
 */
public final class PackForge {
    private static final Object TOOLS = table("toolClasses");
    private static final Object LEVELS = table("toolHarvestLevels");
    private static final Object EFFECTIVE = table("toolEffectiveness");

    private PackForge() {
    }

    private static Object table(String name) {
        try {
            Field field = Class.forName("forge.ForgeHooks", true, PackForge.class.getClassLoader()).getDeclaredField(name);
            field.setAccessible(true);
            return field.get(null);
        } catch (ReflectiveOperationException | LinkageError none) {
            return null; // no such Forge in this game, or one from before it had tool classes
        }
    }

    /** A classic tool can be a pickaxe by registration alone, with no game tool class in its ancestry. */
    public static Object[] tool(int item) {
        Object entry = TOOLS instanceof Map ? ((Map<?, ?>) TOOLS).get(item) : null;
        if (entry instanceof java.util.List) {
            java.util.List<?> pair = (java.util.List<?>) entry;
            if (pair.size() == 2 && pair.get(0) instanceof String && pair.get(1) instanceof Integer) {
                return pair.toArray();
            }
        }
        return null;
    }

    public static Integer level(int block, int metadata, String toolClass) {
        Object level = LEVELS instanceof Map ? ((Map<?, ?>) LEVELS).get(Arrays.asList(block, metadata, toolClass)) : null;
        return level instanceof Integer ? (Integer) level : null;
    }

    public static boolean effective(int block, int metadata, String toolClass) {
        return EFFECTIVE instanceof Collection && ((Collection<?>) EFFECTIVE).contains(Arrays.asList(block, metadata,
                toolClass));
    }
}
