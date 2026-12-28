package lazuria.mods.bridge125.api;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;

/** What a mod's enchanting table offers with 1.2.5's own content kept out ({@code translate/OwnEnchantments}). */
public final class BetaEnchantments {
    /** Thaumcraft's table draws as often before it gives up. */
    private static final int DRAWS = 50;
    private static final Random RANDOM = new Random();
    private static Method draw;

    private BetaEnchantments() {
    }

    /**
     * The enchantments with none in the place of each that is not of the table's own archive, 1.2.5's or another mod's: a
     * number still names the same one. RedPower's against 1.2.5's endermen went on most swords, and Beta has no endermen.
     */
    public static Object[] own(Object[] all) {
        return of(all, BetaContent.type("TCEnchantmentHelper"));
    }

    static Object[] of(Object[] all, Class<?> table) {
        Object[] out = all.clone();
        for (int i = 0; i < out.length; i++) {
            if (out[i] != null && !java.util.Objects.equals(archive(out[i].getClass()), archive(table))) {
                out[i] = null;
            }
        }
        return out;
    }

    /** The file a class came from; null for one of the game's. */
    private static java.net.URL archive(Class<?> type) {
        java.security.CodeSource source = type.getProtectionDomain() == null ? null : type.getProtectionDomain().getCodeSource();
        return source == null ? null : source.getLocation();
    }

    /** The level a table asks for an item, or 0 when none of the mods' enchantments comes to it at that level. */
    public static int level(int level, Object item) {
        for (int i = 0; level > 0 && i < DRAWS; i++) {
            List<?> drawn = drawn(level, item);
            if (drawn != null && !drawn.isEmpty()) {
                return level;
            }
        }
        return 0;
    }

    private static List<?> drawn(int level, Object item) {
        try {
            if (draw == null) {
                draw = BetaContent.type("TCEnchantmentHelper").getMethod("buildEnchantmentList", Random.class, item.getClass(), int.class);
            }
            return (List<?>) draw.invoke(null, RANDOM, item, level);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: Thaumcraft's enchantments", error);
        }
    }
}
