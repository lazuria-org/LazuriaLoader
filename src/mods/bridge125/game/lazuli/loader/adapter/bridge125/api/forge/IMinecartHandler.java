package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.vehicle.MinecartEntity;

/**
 * Forge 1.2.5's minecart handler, told of each cart Beta's patched minecart ticks (at the rail place
 * the tick used), each entity a cart touches, and asked before a player's click on a cart
 * ({@code api/era/CartSites}).
 */
public interface IMinecartHandler {
    void onMinecartUpdate(MinecartEntity cart, int x, int y, int z);

    void onMinecartEntityCollision(MinecartEntity cart, Entity other);

    /** Whether the click goes on, given whether the handlers before let it go on. */
    boolean onMinecartInteract(MinecartEntity cart, PlayerEntity player, boolean canceled);
}
