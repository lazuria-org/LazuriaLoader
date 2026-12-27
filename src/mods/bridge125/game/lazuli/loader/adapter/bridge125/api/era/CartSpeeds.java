package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.entity.vehicle.MinecartEntity;

/**
 * Forge 1.2.5's minecart speed limits and air drag, kept per cart ({@link Carts.State}), and the
 * defaults a new cart takes: 0.4 on rails, on the ground and sideways in the air, no vertical limit
 * (-1), and 0.95 air drag, Beta's own numbers. The getters and setters, and the protected fields a mod
 * cart reads and writes, come here.
 */
public final class CartSpeeds {
    private CartSpeeds() {
    }

    public static void setMaxSpeedRail(MinecartEntity cart, float speed) {
        Carts.of(cart).rail = speed;
    }

    public static float getMaxSpeedGround(MinecartEntity cart) {
        return Carts.of(cart).ground;
    }

    public static void setMaxSpeedGround(MinecartEntity cart, float speed) {
        Carts.of(cart).ground = speed;
    }

    public static float getMaxSpeedAirLateral(MinecartEntity cart) {
        return Carts.of(cart).airLateral;
    }

    public static void setMaxSpeedAirLateral(MinecartEntity cart, float speed) {
        Carts.of(cart).airLateral = speed;
    }

    public static float getMaxSpeedAirVertical(MinecartEntity cart) {
        return Carts.of(cart).airVertical;
    }

    public static void setMaxSpeedAirVertical(MinecartEntity cart, float speed) {
        Carts.of(cart).airVertical = speed;
    }

    public static double getDragAir(MinecartEntity cart) {
        return Carts.of(cart).airDrag;
    }

    public static void setDragAir(MinecartEntity cart, double drag) {
        Carts.of(cart).airDrag = drag;
    }

    /** The protected fields {@code maxSpeedRail}, ... as a mod cart reads and writes them. */
    public static float maxSpeedRail(MinecartEntity cart) {
        return Carts.of(cart).rail;
    }

    public static void maxSpeedRail(MinecartEntity cart, float speed) {
        Carts.of(cart).rail = speed;
    }

    public static float maxSpeedGround(MinecartEntity cart) {
        return Carts.of(cart).ground;
    }

    public static void maxSpeedGround(MinecartEntity cart, float speed) {
        Carts.of(cart).ground = speed;
    }

    public static float maxSpeedAirLateral(MinecartEntity cart) {
        return Carts.of(cart).airLateral;
    }

    public static void maxSpeedAirLateral(MinecartEntity cart, float speed) {
        Carts.of(cart).airLateral = speed;
    }

    public static float maxSpeedAirVertical(MinecartEntity cart) {
        return Carts.of(cart).airVertical;
    }

    public static void maxSpeedAirVertical(MinecartEntity cart, float speed) {
        Carts.of(cart).airVertical = speed;
    }

    public static double dragAir(MinecartEntity cart) {
        return Carts.of(cart).airDrag;
    }

    public static void dragAir(MinecartEntity cart, double drag) {
        Carts.of(cart).airDrag = drag;
    }

    public static boolean canUseRail(MinecartEntity cart) {
        return Carts.of(cart).usesRail;
    }

    public static void canUseRail(MinecartEntity cart, boolean uses) {
        Carts.of(cart).usesRail = uses;
    }

    public static boolean canBePushed(MinecartEntity cart) {
        return Carts.of(cart).pushable;
    }

    public static void canBePushed(MinecartEntity cart, boolean pushable) {
        Carts.of(cart).pushable = pushable;
    }

    /** Forge's static defaults ({@code defaultMaxSpeedRail}, ...). */
    public static float defaultMaxSpeedRail() {
        return Carts.defaultRail;
    }

    public static void defaultMaxSpeedRail(float speed) {
        Carts.defaultRail = speed;
    }

    public static float defaultMaxSpeedGround() {
        return Carts.defaultGround;
    }

    public static void defaultMaxSpeedGround(float speed) {
        Carts.defaultGround = speed;
    }

    public static float defaultMaxSpeedAirLateral() {
        return Carts.defaultAirLateral;
    }

    public static void defaultMaxSpeedAirLateral(float speed) {
        Carts.defaultAirLateral = speed;
    }

    public static float defaultMaxSpeedAirVertical() {
        return Carts.defaultAirVertical;
    }

    public static void defaultMaxSpeedAirVertical(float speed) {
        Carts.defaultAirVertical = speed;
    }

    public static double defaultDragAir() {
        return Carts.defaultAirDrag;
    }

    public static void defaultDragAir(double drag) {
        Carts.defaultAirDrag = drag;
    }
}
