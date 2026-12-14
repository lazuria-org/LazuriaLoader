package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus;

/**
 * Forge 1.2.5's sleep handler: the interface. Beta's beds ask no handler, so only a mod's own call of
 * {@code sleepInBedAt} reaches one (Forestry's tent asks itself).
 */
public interface ISleepHandler {
    PlayerEntity__SleepAllowedStatus sleepInBedAt(PlayerEntity player, int x, int y, int z);
}
