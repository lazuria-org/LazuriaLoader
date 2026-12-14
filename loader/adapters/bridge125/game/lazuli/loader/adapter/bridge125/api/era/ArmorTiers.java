package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Constructor;
import net.minecraft.item.ArmorItem;

/**
 * 1.2.5's armor materials beyond Beta's five: Forge's {@code EnumHelper.addArmorMaterial} adds a constant to 1.2.5's
 * armor material enum (translated out of the player's 1.2.5 JAR), and a 1.2.5 armor item built with one is Beta's
 * armor of cloth's number ({@link Items#armorMaterial}), then takes the material's durability and protection for its
 * slot ({@link #built}). It draws as cloth armor unless it answers its own texture (Forge's
 * {@code IArmorTextureProvider}).
 */
public final class ArmorTiers {
    /** The mod material of the armor item being built, until its Beta constructor ran. */
    private static final ThreadLocal<Object> BUILDING = new ThreadLocal<>();

    private ArmorTiers() {
    }

    /** Forge's {@code EnumHelper.addArmorMaterial(name, durability, reductions, enchantability)}. */
    public static Enum<?> addArmorMaterial(String name, int durability, int[] reductions, int enchantability) {
        try {
            Class<?> type = Vanilla.type("C_40495590");
            Constructor<?> make = type.getDeclaredConstructor(String.class, int.class, int.class, int[].class,
                    int.class);
            int ordinal = ((Object[]) type.getMethod("values").invoke(null)).length;
            return (Enum<?>) Vanilla.newEnum(make, name, ordinal, durability, reductions, enchantability);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the armor material " + name, error);
        }
    }

    /** A 1.2.5 armor item of a mod material is being built: Beta's constructor takes cloth's number. */
    static int building(Object material) {
        BUILDING.set(material);
        return 0;
    }

    /**
     * The armor item was built ({@code Ctors}): one of a mod material takes the material's durability
     * ({@code getDurability(slot)}) and protection ({@code getDamageReductionAmount(slot)}) for its slot.
     */
    public static void built(Object item) {
        Object material = BUILDING.get();
        BUILDING.remove();
        if (material == null) {
            return;
        }
        ArmorItem armor = (ArmorItem) item;
        try {
            int durability = (Integer) material.getClass().getMethod("m_62103573", int.class).invoke(material, armor.slot);
            int protection = (Integer) material.getClass().getMethod("m_59803305", int.class).invoke(material, armor.slot);
            armor.setMaxDamage(durability);
            lazuli.loader.hooks.b173.Access.armor_protection_set(armor, protection); // final on Beta
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: the armor of " + material, error);
        }
    }
}
