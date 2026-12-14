package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import lazuli.loader.adapter.bridge125.api.forge.ArmorProperties;
import lazuli.loader.adapter.bridge125.api.forge.ISpecialArmor;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's armor on a player wearing a Forge {@link ISpecialArmor} piece: the hit and the HUD's armor
 * points go as Forge's {@code ArmorProperties.ApplyArmor} and {@code getTotalArmorValue} take them, asked
 * by Beta's {@code PlayerEntity.applyDamage} and {@code PlayerInventory.getArmorProtection} while 1.2.5 mods
 * are installed ({@code PlayerSites}). A player wearing none keeps Beta's armor.
 *
 * <p>Each piece takes its share in turn, higher priority first: Beta's armor its protection in 25ths, a
 * special piece what its {@code getProperties} answers. Shares of one priority above the whole are scaled
 * down to it, each piece takes at most its most, and the damage left goes on to the next priority. A
 * piece wears by its share in half hearts, at least 1. Beta passes no cause with a hit, so the pieces are
 * told 1.2.5's generic damage, or the source a 1.2.5 mod's {@code attackEntityFrom} named.
 */
public final class Armors {
    private static final Map<PlayerEntity, Integer> CARRY = new WeakHashMap<>();
    /** The 1.2.5 damage source of the hit under way, when a mod named one ({@code Mobs.takeDamage}). */
    static final ThreadLocal<Object> SOURCE = new ThreadLocal<>();

    /** The armor texture names Beta's player renderer draws worn armor with, by sprite index ({@code PlayerSites}). */
    private static volatile String[] variants = {"cloth", "chain", "iron", "diamond", "gold"};

    private Armors() {
    }

    public static String[] variants() {
        return variants;
    }

    /**
     * The texture Beta's player renderer binds for the armor in {@code slot} (3 the helmet, 0 the boots): the file
     * a Forge {@code IArmorTextureProvider} piece answers, else Beta's {@code path}.
     */
    public static String texture(String path, PlayerEntity player, int slot) {
        ItemStack worn = player.inventory.getArmor(3 - slot);
        Item item = worn == null ? null : worn.getItem();
        return item instanceof lazuli.loader.adapter.bridge125.api.forge.IArmorTextureProvider
                ? ((lazuli.loader.adapter.bridge125.api.forge.IArmorTextureProvider) item).getArmorTextureFile(worn)
                : path;
    }

    /**
     * ModLoader's {@code addArmor(name)}: the sprite index of the armor drawn from {@code /armor/<name>_1.png}
     * and {@code _2.png}, added after Beta's five when new.
     */
    public static synchronized int addVariant(String name) {
        List<String> known = new ArrayList<>(java.util.Arrays.asList(variants));
        if (!known.contains(name)) {
            known.add(name);
            variants = known.toArray(new String[0]);
        }
        return known.indexOf(name);
    }

    /** The damage left after the armor, or -1 when the player wears no Forge special armor. */
    public static int applied(PlayerEntity player, int amount) {
        ItemStack[] armor = player.inventory.armor;
        if (!special(armor)) {
            return -1;
        }
        Object source = source();
        double left = amount * 25.0;
        List<ArmorProperties> shares = new ArrayList<>();
        for (int slot = 0; slot < armor.length; slot++) {
            ArmorProperties share = share(player, armor[slot], source, left / 25, slot);
            if (share != null) {
                share.Slot = slot;
                shares.add(share);
            }
        }
        Collections.sort(shares);
        for (int from = 0; from < shares.size();) {
            int to = from;
            double sum = 0;
            while (to < shares.size() && shares.get(to).Priority == shares.get(from).Priority) {
                sum += shares.get(to++).AbsorbRatio;
            }
            double taken = 0;
            for (ArmorProperties share : shares.subList(from, to)) {
                double absorbed = Math.min(left * share.AbsorbRatio / Math.max(1, sum), share.AbsorbMax);
                taken += absorbed;
                wear(player, armor, share.Slot, source, absorbed);
            }
            left -= taken;
            from = to;
        }
        Integer carry = CARRY.get(player);
        left += carry == null ? 0 : carry;
        CARRY.put(player, (int) left % 25);
        return (int) (left / 25);
    }

    /** Forge's armor points of the inventory's pieces, or -1 when it holds no Forge special armor. */
    public static int display(PlayerInventory inventory) {
        if (!special(inventory.armor)) {
            return -1;
        }
        int points = 0;
        for (int slot = 0; slot < inventory.armor.length; slot++) {
            ItemStack stack = inventory.armor[slot];
            Item item = stack == null ? null : stack.getItem();
            if (item instanceof ISpecialArmor) {
                points += ((ISpecialArmor) item).getArmorDisplay(inventory.player, stack, slot);
            } else if (item instanceof ArmorItem) {
                points += ((ArmorItem) item).protection;
            }
        }
        return points;
    }

    private static boolean special(ItemStack[] armor) {
        for (ItemStack stack : armor) {
            if (stack != null && stack.getItem() instanceof ISpecialArmor) {
                return true;
            }
        }
        return false;
    }

    private static ArmorProperties share(PlayerEntity player, ItemStack stack, Object source, double damage, int slot) {
        Item item = stack == null ? null : stack.getItem();
        if (item instanceof ISpecialArmor) {
            Method own = method(item, "getProperties", double.class);
            return ((ArmorProperties) Overrides.call(own, item, player, stack, source, damage, slot)).copy();
        }
        if (item instanceof ArmorItem && !bypassesArmor(source)) {
            return new ArmorProperties(0, ((ArmorItem) item).protection / 25.0,
                    stack.getMaxDamage() + 1 - stack.getDamage());
        }
        return null;
    }

    /** The piece wears by its share: a special piece by its {@code damageArmor}, Beta's as Beta's armor wears. */
    private static void wear(PlayerEntity player, ItemStack[] armor, int slot, Object source, double absorbed) {
        if (absorbed <= 0) {
            return;
        }
        ItemStack stack = armor[slot];
        int wear = Math.max(1, (int) (absorbed / 25));
        if (stack.getItem() instanceof ISpecialArmor) {
            Overrides.call(method(stack.getItem(), "damageArmor", int.class), stack.getItem(), player, stack, source,
                    wear, slot);
        } else {
            stack.takeDamageAndBreak(wear, player);
        }
        if (stack.size <= 0) {
            stack.onRemoved(player);
            armor[slot] = null;
        }
    }

    private static Method method(Item item, String name, Class<?> amount) {
        try {
            return item.getClass().getMethod(name, net.minecraft.entity.mob.MobEntity.class, ItemStack.class,
                    Vanilla.type(DAMAGE_SOURCE), amount, int.class);
        } catch (NoSuchMethodException error) {
            throw new IllegalStateException("1.2.5 bridge: the special armor " + item + " lacks " + name, error);
        }
    }

    private static final String DAMAGE_SOURCE = "C_83334639";

    private static Object source() {
        Object named = SOURCE.get();
        if (named != null) {
            return named;
        }
        try {
            return Vanilla.type(DAMAGE_SOURCE).getField("f_38698910").get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: DamageSource.generic", error);
        }
    }

    private static boolean bypassesArmor(Object source) {
        try {
            return (Boolean) Vanilla.type(DAMAGE_SOURCE).getMethod("m_80167528").invoke(source);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: DamageSource.isUnblockable", error);
        }
    }
}
