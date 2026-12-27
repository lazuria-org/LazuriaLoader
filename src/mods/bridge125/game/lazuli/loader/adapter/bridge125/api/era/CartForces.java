package lazuli.loader.adapter.bridge125.api.era;

import java.lang.reflect.Method;
import net.minecraft.entity.vehicle.MinecartEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Forge 1.2.5's {@code applyDragAndPushForces()} and {@code updatePushForces()} on Beta's minecart: where
 * Beta's tick drags an empty cart on a rail (its furnace push, then 0.96) and where it turns a furnace cart's
 * push along the rail, a mod cart's own override runs instead ({@link CartEvents#kind}). Railcraft's tunnel
 * bore drags only (no furnace 0.9) and its steam cart pushes at 0.4. Forge's defaults, for a {@code super}
 * call, are Beta's furnace code on Forge's {@code isPoweredCart()} and {@code getDrag()}.
 */
public final class CartForces {
    private static final Overrides DRAGS = new Overrides("applyDragAndPushForces");
    private static final Overrides PUSHES = new Overrides("updatePushForces");

    private CartForces() {
    }

    /** Whether a mod cart declares its own {@code applyDragAndPushForces()}. */
    static boolean dragsAndPushesItself(MinecartEntity cart) {
        return !Carts.beta(cart) && DRAGS.declared(cart) != null;
    }

    /** Whether a mod cart declares its own {@code updatePushForces()}. */
    static boolean updatesPushItself(MinecartEntity cart) {
        return !Carts.beta(cart) && PUSHES.declared(cart) != null;
    }

    public static void applyDragAndPushForces(MinecartEntity cart) {
        Method own = Carts.beta(cart) ? null : DRAGS.declared(cart);
        if (own != null) {
            Overrides.call(own, cart);
        } else {
            applyDragAndPushForcesSuper(cart);
        }
    }

    public static void applyDragAndPushForcesSuper(MinecartEntity cart) {
        if (Carts.isPoweredCart(cart)) {
            double push = MathHelper.sqrt(cart.pushX * cart.pushX + cart.pushZ * cart.pushZ);
            if (push > 0.01) {
                cart.pushX /= push;
                cart.pushZ /= push;
                cart.velocityX *= 0.8;
                cart.velocityY *= 0.0;
                cart.velocityZ *= 0.8;
                cart.velocityX += cart.pushX * 0.04;
                cart.velocityZ += cart.pushZ * 0.04;
            } else {
                cart.velocityX *= 0.9;
                cart.velocityY *= 0.0;
                cart.velocityZ *= 0.9;
            }
        }
        cart.velocityX *= Carts.getDrag(cart);
        cart.velocityY *= 0.0;
        cart.velocityZ *= Carts.getDrag(cart);
    }

    public static void updatePushForces(MinecartEntity cart) {
        Method own = Carts.beta(cart) ? null : PUSHES.declared(cart);
        if (own != null) {
            Overrides.call(own, cart);
        } else {
            updatePushForcesSuper(cart);
        }
    }

    public static void updatePushForcesSuper(MinecartEntity cart) {
        if (!Carts.isPoweredCart(cart)) {
            return;
        }
        double push = MathHelper.sqrt(cart.pushX * cart.pushX + cart.pushZ * cart.pushZ);
        if (push > 0.01 && cart.velocityX * cart.velocityX + cart.velocityZ * cart.velocityZ > 0.001) {
            cart.pushX /= push;
            cart.pushZ /= push;
            if (cart.pushX * cart.velocityX + cart.pushZ * cart.velocityZ < 0.0) {
                cart.pushX = 0.0;
                cart.pushZ = 0.0;
            } else {
                cart.pushX = cart.velocityX;
                cart.pushZ = cart.velocityZ;
            }
        }
    }
}
