package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.item.ItemStack;

/**
 * What 1.2.5's enchantments do in Beta's combat, mining and item wear. The numbers are 1.2.5's own: its
 * {@code EnchantmentHelper}, translated from the player's JAR beside {@code Enchantment} whenever a mod reaches
 * enchantments, answers each level and bonus; this class applies them where Beta's player attacks, mines, takes
 * damage and wears a stack ({@code EnchantSites}, {@link Harvest}). A stack without an {@code ench} list never asks it,
 * so Beta's own stacks play as before. Without the translated helper (no mod reached enchantments) nothing applies.
 */
public final class EnchantEffects {
    private static final String HELPER = "C_47465897";
    private static final Map<PlayerEntity, int[]> CARRIED = new WeakHashMap<>();
    private static final ThreadLocal<Entity> ATTACKER = new ThreadLocal<>();
    private static Class<?> helper;
    private static boolean looked;

    private EnchantEffects() {
    }

    private static synchronized Class<?> helper() {
        if (!looked) {
            looked = true;
            try {
                helper = Vanilla.type(HELPER);
            } catch (IllegalStateException absent) {
                helper = null; // no mod reached enchantments, so no stack carries one
            }
        }
        return helper;
    }

    /** The helper's answer {@code name(args)} by its 1.2.5 parameter types, 0 without the helper. */
    private static int ask(String name, Class<?>[] types, Object... args) {
        Class<?> type = helper();
        if (type == null) {
            return 0;
        }
        try {
            Method method = type.getMethod(name, types);
            return (Integer) method.invoke(null, args);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("1.2.5 bridge: EnchantmentHelper." + name, error);
        }
    }

    private static boolean enchanted(ItemStack stack) {
        return stack != null && Enchants.hasEnchantments(stack);
    }

    private static boolean armorEnchanted(PlayerInventory inventory) {
        for (ItemStack piece : inventory.armor) {
            if (enchanted(piece)) {
                return true;
            }
        }
        return false;
    }

    /** The held item's damage against {@code target} with its enchantments' extra damage (sharpness, smite, bane). */
    public static int attackDamage(int damage, PlayerEntity player, Entity target) {
        if (!(target instanceof MobEntity) || !enchanted(player.inventory.getSelectedItem())) {
            return damage;
        }
        return damage + ask("m_60151433", new Class<?>[] {PlayerInventory.class, MobEntity.class}, player.inventory,
                target);
    }

    /**
     * The player's hit of {@code target}: Beta's damage, then, when it went through, the held item's knockback
     * pushes the target along where the player looks (and slows the player), and its fire aspect sets it on fire.
     */
    public static boolean hit(Entity target, Entity attacker, int damage) {
        boolean hurt = target.takeDamage(attacker, damage);
        if (!hurt || !(attacker instanceof PlayerEntity) || !(target instanceof MobEntity)) {
            return hurt;
        }
        PlayerEntity player = (PlayerEntity) attacker;
        if (!enchanted(player.inventory.getSelectedItem())) {
            return true;
        }
        Class<?>[] types = {PlayerInventory.class, MobEntity.class};
        int push = ask("m_81396724", types, player.inventory, target);
        if (push > 0) {
            double facing = Math.toRadians(player.yaw);
            target.addVelocity(-Math.sin(facing) * push / 2.0, 0.1, Math.cos(facing) * push / 2.0);
            player.velocityX *= 0.6;
            player.velocityZ *= 0.6;
        }
        int fire = ask("m_06994827", types, player.inventory, target);
        if (fire > 0) {
            Mobs.setOnFireFor(target, fire * 4);
        }
        return true;
    }

    /** Who attacks the player while Beta's damage runs ({@code null} once it ran). */
    public static void attacker(Entity attacker) {
        if (attacker == null) {
            ATTACKER.remove();
        } else {
            ATTACKER.set(attacker);
        }
    }

    /**
     * The damage the player's armor left, less its armor's protection enchantments against the damage's 1.2.5
     * source, which carry what a part of a point leaves to the next damage, as 1.2.5's armor does. Beta's own
     * hits name theirs ({@code damage/Causes}); a Beta mod's hit with no attacker has none.
     */
    public static int protect(int amount, PlayerEntity player) {
        Entity attacker = ATTACKER.get();
        boolean named = lazuria.mods.bridge125.api.era.damage.Causes.SOURCE.get() != null;
        if (amount <= 0 || attacker == null && !named || !armorEnchanted(player.inventory) || helper() == null) {
            return amount;
        }
        Object source = Mobs.source(attacker);
        int points = Math.min(20, ask("m_31984495", new Class<?>[] {PlayerInventory.class, Vanilla.type(
                "C_83334639")}, player.inventory, source));
        if (points <= 0) {
            return amount;
        }
        int[] carried;
        synchronized (CARRIED) {
            carried = CARRIED.computeIfAbsent(player, p -> new int[1]);
        }
        int scaled = amount * (25 - points) + carried[0];
        carried[0] = scaled % 25;
        return scaled / 25;
    }

    /** Whether the held item's unbreaking spares a player's stack this wear, as 1.2.5 rolls it on the world's random. */
    public static boolean spared(ItemStack stack, int amount, Entity entity) {
        if (amount <= 0 || !(entity instanceof PlayerEntity) || !stack.isDamageable()) {
            return false;
        }
        PlayerEntity player = (PlayerEntity) entity;
        if (!enchanted(player.inventory.getSelectedItem())) {
            return false;
        }
        int level = ask("m_62246019", new Class<?>[] {PlayerInventory.class}, player.inventory);
        return level > 0 && entity.world.random.nextInt(level + 1) > 0;
    }

    /** The held item's efficiency bonus to its mining speed on a block it harvests: 0, or its level squared and one. */
    static float efficiency(PlayerEntity player, Block block, int metadata) {
        if (!enchanted(player.inventory.getSelectedItem()) || !Harvest.canHarvest(player, block, metadata)) {
            return 0;
        }
        int level = ask("m_36663327", new Class<?>[] {PlayerInventory.class}, player.inventory);
        return level > 0 ? level * level + 1 : 0;
    }
}
