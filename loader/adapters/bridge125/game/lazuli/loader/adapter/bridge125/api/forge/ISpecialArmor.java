package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's armor that decides itself how much damage it takes and how it wears
 * ({@code api/era/Armors}). Its other two methods, {@code getProperties(entity, armor, source, damage,
 * slot)} and {@code damageArmor(entity, armor, source, damage, slot)}, take 1.2.5's {@code DamageSource},
 * which only the player's 1.2.5 JAR has: the bridge calls them on the armor's class by name, so they are
 * not declared here.
 */
public interface ISpecialArmor {
    /** The armor points the HUD shows for the piece. */
    int getArmorDisplay(PlayerEntity player, ItemStack armor, int slot);
}
