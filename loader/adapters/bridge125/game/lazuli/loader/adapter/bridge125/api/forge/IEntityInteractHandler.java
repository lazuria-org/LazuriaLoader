package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Forge 1.2.5's entity interaction handler: asked, in registration order, before a player attacks an
 * entity ({@code attack} true) or right-clicks one ({@link ForgeHooks#onEntityInteract}); false stops it.
 */
public interface IEntityInteractHandler {
    boolean onEntityInteract(PlayerEntity player, Entity entity, boolean attack);
}
