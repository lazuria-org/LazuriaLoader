package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.util.math.Box;

/**
 * Forge 1.2.5's minecart collision handler, one for all carts once a mod sets it: a cart's collisions
 * with entities and its collision boxes are the handler's instead of Beta's ({@code api/era/CartSites}).
 */
public interface IMinecartCollisionHandler {
    void onEntityCollision(MinecartEntity cart, Entity other);

    Box getCollisionBox(MinecartEntity cart, Entity other);

    Box getMinecartCollisionBox(MinecartEntity cart);

    Box getBoundingBox(MinecartEntity cart);
}
