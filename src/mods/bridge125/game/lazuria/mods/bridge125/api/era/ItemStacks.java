package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Field;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/**
 * 1.2.5's item stack tag ({@code stackTagCompound}) on Beta's item stack. The loader adds the field
 * to the game's class and calls {@link #written}, {@link #read}, {@link #copied} and
 * {@link #andTags} from Beta's own save, load, copy, split and compare methods; the other members
 * are what a 1.2.5 mod calls in place of {@code hasTagCompound}, {@code getTagCompound},
 * {@code setTagCompound}, {@code loadItemStackFromNBT} and the field itself.
 */
public final class ItemStacks {
    private static Field tag;

    private ItemStacks() {
    }

    private static Field field() {
        if (tag == null) {
            try {
                tag = ItemStack.class.getField("lazuria$tag");
            } catch (NoSuchFieldException error) {
                throw new IllegalStateException("1.2.5 bridge: the item stack has no tag field", error);
            }
        }
        return tag;
    }

    /** The stack's tag, or {@code null}. */
    public static NbtCompound nbt(ItemStack stack) {
        try {
            return (NbtCompound) field().get(stack);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static void nbt(ItemStack stack, NbtCompound value) {
        try {
            field().set(stack, value);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    public static boolean hasNbt(ItemStack stack) {
        return nbt(stack) != null;
    }

    public static NbtCompound getNbt(ItemStack stack) {
        return nbt(stack);
    }

    public static void setNbt(ItemStack stack, NbtCompound value) {
        nbt(stack, value);
    }

    /** {@code loadItemStackFromNBT}: the saved stack, or {@code null} when its item is unknown. */
    public static ItemStack fromNbt(NbtCompound saved) {
        ItemStack stack = new ItemStack(saved);
        return stack.id >= 0 && stack.id < Item.BY_ID.length && Item.BY_ID[stack.id] != null ? stack : null;
    }

    /** End of Beta's {@code writeNbt}: the tag is saved as {@code tag}. */
    public static void written(ItemStack stack, NbtCompound saved) {
        NbtCompound value = nbt(stack);
        if (value != null) {
            saved.putCompound("tag", value);
        }
    }

    /** End of Beta's {@code readNbt}. */
    public static void read(ItemStack stack, NbtCompound saved) {
        if (saved.contains("tag")) {
            nbt(stack, saved.getCompound("tag"));
        }
    }

    /** End of Beta's {@code copy} and {@code split}: the new stack gets a copy of the tag. */
    public static ItemStack copied(ItemStack result, ItemStack source) {
        NbtCompound value = nbt(source);
        if (result != null && value != null) {
            nbt(result, (NbtCompound) Nbts.copy(value));
        }
        return result;
    }

    /** End of Beta's instance {@code matches} (1.2.5's {@code isItemStackEqual}): the tags too. */
    public static boolean andTags(boolean equal, ItemStack a, ItemStack b) {
        return equal && tagsEqual(a, b);
    }

    /** A transfer keeps the damage check even for items whose recipes ignore damage. */
    public static boolean sameContents(ItemStack a, ItemStack b) {
        return a.matchesItem(b) && tagsEqual(a, b);
    }

    /** Whether two stacks of Beta's inventories and menus may become one: of one item, and with the same tag. */
    public static boolean mergeable(ItemStack a, ItemStack b) {
        return a.id == b.id && tagsEqual(a, b);
    }

    /** The compactor takes small stacks into a counter, then recreates up to 64 items without tags. */
    public static boolean compactable(ItemStack stack) {
        return stack != null && stack.size > 0 && stack.size < 16 && stack.getMaxSize() >= 64 && nbt(stack) == null;
    }

    /** 1.2.5's {@code areItemStackTagsEqual}. */
    public static boolean tagsEqual(ItemStack a, ItemStack b) {
        if (a == null || b == null) {
            return a == b;
        }
        NbtCompound x = nbt(a);
        NbtCompound y = nbt(b);
        return x == null ? y == null : y != null && Nbts.equal(x, y);
    }

    /**
     * 1.2.5's {@code damageItem(amount, living)}: Beta's {@code takeDamageAndBreak}, which takes any entity. Beta
     * has no unbreaking enchantment, and a broken stack makes no particles or sound there.
     */
    public static void takeDamageAndBreak(ItemStack stack, int amount, net.minecraft.entity.mob.MobEntity living) {
        stack.takeDamageAndBreak(amount, living);
    }

    /**
     * 1.2.5's {@code onCrafting(world, player, amount)}: Beta's {@code onResult(world, player)}, which
     * counts the crafted stack in the player's statistics and tells the item.
     */
    public static void onResult(ItemStack stack, net.minecraft.world.World world,
            net.minecraft.entity.mob.player.PlayerEntity player, int amount) {
        stack.onResult(world, player);
    }
}
