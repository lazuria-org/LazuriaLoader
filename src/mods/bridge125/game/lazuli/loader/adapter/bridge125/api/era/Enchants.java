package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Item__Tier;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;

/**
 * 1.2.5's enchantments on Beta's item stacks: the list of {id, level} a stack's tag keeps under {@code ench}, as 1.2.5
 * keeps it, and the enchantability of items and tool tiers. Beta's combat, mining and armor never read the list, so an
 * enchantment a mod puts on a stack is kept and shown to mods, and changes nothing Beta does.
 */
public final class Enchants {
    private static final String LIST = "ench";
    /** 1.2.5's enchantability of Beta's tool tiers, by their order: wood, stone, iron, diamond, gold. */
    private static final int[] TIERS = {15, 5, 14, 10, 22};
    /** 1.2.5's enchantability of Beta's armor materials, by Beta's number: leather, chain, iron, diamond, gold. */
    private static final int[] ARMOR = {15, 12, 9, 10, 25};
    /** The enchantability of tiers Forge's {@code EnumHelper.addToolMaterial} added. */
    private static final Map<Item__Tier, Integer> ADDED = new ConcurrentHashMap<>();
    private static final Overrides ENCHANTABILITY = new Overrides("m_04136284");
    private static final Overrides TOOL = new Overrides("m_04814165", ItemStack.class);

    private Enchants() {
    }

    /** 1.2.5's {@code ItemStack.isItemEnchantable()}: a tool of the item's own judging, not enchanted yet. */
    public static boolean isEnchantable(ItemStack stack) {
        Item item = stack.getItem();
        Method own = TOOL.of(item);
        boolean tool = own != null ? (Boolean) Overrides.call(own, item, stack) : item.getMaxStackSize() == 1
                && item.isDamageable();
        return tool && !hasEnchantments(stack);
    }

    /** 1.2.5's {@code ItemStack.addEnchantment(enchantment, level)}: one more {id, level} on the stack's list. */
    public static void addEnchantment(ItemStack stack, Object enchantment, int level) {
        NbtCompound tag = ItemStacks.getNbt(stack);
        if (tag == null) {
            tag = new NbtCompound();
            ItemStacks.setNbt(stack, tag);
        }
        if (!tag.contains(LIST)) {
            tag.put(LIST, new NbtList());
        }
        NbtCompound entry = new NbtCompound();
        entry.putShort("id", (short) id(enchantment));
        entry.putShort("lvl", (short) (byte) level);
        tag.getList(LIST).addElement(entry);
    }

    /** 1.2.5's {@code ItemStack.isItemEnchanted()}: whether the stack's tag has a list of enchantments. */
    public static boolean hasEnchantments(ItemStack stack) {
        NbtCompound tag = ItemStacks.getNbt(stack);
        return tag != null && tag.contains(LIST);
    }

    /** 1.2.5's {@code ItemStack.getEnchantmentTagList()}: the list, or {@code null} for a stack with none. */
    public static NbtList getEnchantments(ItemStack stack) {
        NbtCompound tag = ItemStacks.getNbt(stack);
        return tag == null || !tag.contains(LIST) ? null : tag.getList(LIST);
    }

    /** 1.2.5's {@code ItemStack.getMaxItemUseDuration()}: the item's answer for the stack ({@link Players}). */
    public static int useDuration(ItemStack stack) {
        return Players.useDuration(stack.getItem(), stack);
    }

    /** 1.2.5's {@code Item.getItemEnchantability()}: the item's override, else by Beta's kind of item. */
    public static int enchantability(Item item) {
        Method own = ENCHANTABILITY.of(item);
        return own != null ? (Integer) Overrides.call(own, item) : enchantabilitySuper(item);
    }

    /** A tool takes its tier's, a sword the tier of its durability's, armor its material's; anything else none. */
    public static int enchantabilitySuper(Item item) {
        if (item instanceof ToolItem) {
            return tier(((ToolItem) item).tier);
        } else if (item instanceof SwordItem) {
            for (Item__Tier tier : Item__Tier.values()) {
                if (tier.getDurability() == item.getMaxDamage()) {
                    return tier(tier);
                }
            }
        } else if (item instanceof ArmorItem) {
            int material = ((ArmorItem) item).material;
            return material >= 0 && material < ARMOR.length ? ARMOR[material] : 0;
        }
        return 0;
    }

    /** 1.2.5's {@code EnumToolMaterial.getEnchantability()}. */
    public static int tier(Item__Tier tier) {
        Integer added = ADDED.get(tier);
        return added != null ? added : tier.ordinal() < TIERS.length ? TIERS[tier.ordinal()] : 0;
    }

    /**
     * Forge's {@code EnumHelper.addToolMaterial(name, level, durability, speed, damage, enchantability)}: a constant
     * added to Beta's tool tiers, as Forge adds one to 1.2.5's, with its enchantability kept here.
     */
    public static Item__Tier addToolMaterial(String name, int level, int durability, float speed, int damage,
            int enchantability) {
        try {
            java.lang.reflect.Constructor<Item__Tier> make = Item__Tier.class.getDeclaredConstructor(String.class,
                    int.class, int.class, int.class, float.class, int.class);
            Item__Tier tier = (Item__Tier) Vanilla.newEnum(make, name, Item__Tier.values().length, level, durability,
                    speed, damage);
            ADDED.put(tier, enchantability);
            return tier;
        } catch (NoSuchMethodException error) {
            throw new IllegalStateException("1.2.5 bridge: the tool material " + name, error);
        }
    }

    private static int id(Object enchantment) {
        try {
            return enchantment.getClass().getField("f_24269289").getInt(enchantment);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the id of " + enchantment, error);
        }
    }
}
