package lazuria.mods.bridge125.api.era;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * A 1.2.5 item's sprite and name for a damage it does not know (rule {@code bridge125.item-probes}). Beta-era item
 * lists find an item's kinds by asking damage after damage until the item throws: HowManyItems stops at a
 * {@code NullPointerException} or an {@code IndexOutOfBoundsException}, what Beta's own items throw past their
 * names. 1.2.5's lists ask Forge's creative items instead, so a 1.2.5 item may refuse an unknown damage another way
 * (Railcraft's tracks throw "Unknown Track Spec"), and that ended the game when a screen opened on a mixed host. Beta's
 * {@code Item.getSprite(stack)} and {@code ItemStack.getTranslationKey()} ask here: a 1.2.5 item's refusal reaches
 * the caller as an {@code IndexOutOfBoundsException} with its message and cause; a null or an index out of bounds,
 * and any other item's answer, as they are.
 */
public final class ItemProbes {
    private static final Set<Item> ERA125 = Collections.synchronizedSet(
            Collections.newSetFromMap(new IdentityHashMap<Item, Boolean>()));

    private ItemProbes() {
    }

    /** Notes an item a 1.2.5 mod made. */
    public static void era125(Item item) {
        ERA125.add(item);
    }

    /** The items 1.2.5 mods made. */
    public static java.util.List<Item> era125() {
        synchronized (ERA125) {
            return new java.util.ArrayList<>(ERA125);
        }
    }

    /** Whether a 1.2.5 mod made the item. */
    public static boolean isEra125(Item item) {
        return ERA125.contains(item);
    }

    /** {@code item.getSprite(damage)}, a 1.2.5 item's refusal as an index out of bounds. */
    public static int sprite(Item item, int damage) {
        try {
            return item.getSprite(damage);
        } catch (RuntimeException refused) {
            throw unknown(item, refused);
        }
    }

    /** {@code item.getTranslationKey(stack)}, a 1.2.5 item's refusal as an index out of bounds. */
    public static String key(Item item, ItemStack stack) {
        try {
            return item.getTranslationKey(stack);
        } catch (RuntimeException refused) {
            throw unknown(item, refused);
        }
    }

    private static RuntimeException unknown(Item item, RuntimeException refused) {
        if (!ERA125.contains(item) || refused instanceof IndexOutOfBoundsException
                || refused instanceof NullPointerException) {
            return refused;
        }
        IndexOutOfBoundsException out = new IndexOutOfBoundsException(refused.getMessage());
        out.initCause(refused);
        return out;
    }
}
