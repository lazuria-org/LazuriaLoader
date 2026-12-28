package lazuria.mods.bridge125.api;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Random;
import lazuria.mods.bridge125.api.era.CodeSources;

/** What a mod's enchanting table offers with 1.2.5's own content kept out ({@code translate/OwnEnchantments}). */
public final class BetaEnchantments {
    /** Thaumcraft's table draws as often before it gives up. */
    private static final int DRAWS = 50;
    private static final Random RANDOM = new Random();
    private static Method draw;

    private BetaEnchantments() {
    }

    /** The enchantments with none in the place of each that is 1.2.5's own: a number still names the same one. */
    public static Object[] own(Object[] all) {
        Object[] out = all.clone();
        for (int i = 0; i < out.length; i++) {
            if (out[i] != null && !CodeSources.translated(out[i].getClass())) {
                out[i] = null;
            }
        }
        return out;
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
