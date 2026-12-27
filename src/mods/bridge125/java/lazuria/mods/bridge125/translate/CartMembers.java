package lazuria.mods.bridge125.translate;

import java.util.Map;
import lazuria.mods.bridge125.sites.CartSites;

/**
 * The redirects of Forge 1.2.5's minecart and rail members, and of the 1.2.5 minecart members Beta keeps
 * as fields: what a cart is, drops and is placed with, its speed limits and drag, the collision handler,
 * the rail hooks, and a cart's fuel flag, damage, hurt timer and swing side. Each goes to
 * {@code api/era/Carts}, {@code CartSpeeds} or {@code Rails} (keys and helpers as in {@link Era125Members}),
 * which call a mod cart's or rail's override, else Forge's default. Beta's patched minecart asks the same
 * ({@link CartSites}).
 */
public final class CartMembers {
    /** The Forge cart and rail hooks the patched minecart and rails call (1.2.5 name and descriptor, class). */
    static final String[][] HOOKED = {{"canBeRidden()Z", "ama"}, {"isStorageCart()Z", "ama"},
        {"isPoweredCart()Z", "ama"}, {"getCartItem()Laan;", "ama"}, {"getItemsDropped()Ljava/util/List;", "ama"},
        {"dropCartAsItem()V", "ama"}, {"canUseRail()Z", "ama"}, {"updateFuel()V", "ama"},
        {"applyDragAndPushForces()V", "ama"}, {"updatePushForces()V", "ama"}, {"getMinecartType()I", "ama"}, {"getBasicRailMetadata(Lali;Lama;III)I", "aez"},
        {"getRailMaxSpeed(Lxd;Lama;III)F", "aez"}, {"onMinecartPass(Lxd;Lama;III)V", "aez"},
        {"isFlexibleRail(Lxd;III)Z", "aez"}, {"canMakeSlopes(Lxd;III)Z", "aez"}, {"hasPowerBit(Lxd;III)Z", "aez"}};

    private CartMembers() {
    }

    static void into(Map<String, String> redirects) {
        String[] carts = {"isPoweredCart()Z", "isStorageCart()Z", "canBeRidden()Z", "getCartItem()Laan;",
            "getItemsDropped()Ljava/util/List;", "dropCartAsItem()V", "canUseRail()Z", "setCanUseRail(Z)V",
            "shouldDoRailFunctions()Z", "getMinecartType()I", "getDrag()D", "updateFuel()V", "getMaxSpeedRail()F",
            "getCollisionHandler()Lforge/IMinecartCollisionHandler;",
            "setCollisionHandler(Lforge/IMinecartCollisionHandler;)V"};
        for (String member : carts) {
            redirects.put("ama." + member, "Carts." + member.substring(0, member.indexOf('(')));
        }
        String[] speeds = {"setMaxSpeedRail(F)V", "getMaxSpeedGround()F", "setMaxSpeedGround(F)V",
            "getMaxSpeedAirLateral()F", "setMaxSpeedAirLateral(F)V", "getMaxSpeedAirVertical()F",
            "setMaxSpeedAirVertical(F)V", "getDragAir()D", "setDragAir(D)V", "maxSpeedRail F", "maxSpeedGround F",
            "maxSpeedAirLateral F", "maxSpeedAirVertical F", "dragAir D", "canUseRail Z", "canBePushed Z",
            "defaultMaxSpeedRail F", "defaultMaxSpeedGround F", "defaultMaxSpeedAirLateral F",
            "defaultMaxSpeedAirVertical F", "defaultDragAir D"};
        for (String member : speeds) {
            int end = member.indexOf('(') > 0 ? member.indexOf('(') : member.indexOf(' ');
            redirects.put("ama." + member, "CartSpeeds." + member.substring(0, end));
        }
        // Forge's entity data (api/era/EntityData), saved with the entity, and the cart's inventory, private on Beta
        redirects.put("ama.applyDragAndPushForces()V", "CartForces.applyDragAndPushForces");
        redirects.put("ama.updatePushForces()V", "CartForces.updatePushForces");
        redirects.put("nn.getEntityData()Lady;", "EntityData.getEntityData");
        redirects.put("ama.d [Laan;", "Carts.inventory");
        // 1.2.5's fuel flag, damage, hurt timer and swing side, which Beta keeps as fields
        redirects.put("ama.n()Z", "Carts.hasFuel");
        redirects.put("ama.a(Z)V", "Carts.setHasFuel");
        redirects.put("ama.o()I", "Carts.getDamage");
        redirects.put("ama.p()I", "Carts.getDamagedTimer");
        redirects.put("ama.r()I", "Carts.getDamagedSwingDirection");
        String[] rails = {"getBasicRailMetadata(Lali;Lama;III)I", "getRailMaxSpeed(Lxd;Lama;III)F",
            "onMinecartPass(Lxd;Lama;III)V", "isFlexibleRail(Lxd;III)Z", "canMakeSlopes(Lxd;III)Z",
            "hasPowerBit(Lxd;III)Z"};
        for (String member : rails) {
            redirects.put("aez." + member, "Rails." + member.substring(0, member.indexOf('(')));
        }
    }

    /** Whether the patched minecart or rails call this Forge hook (1.2.5 name and descriptor) of the class. */
    static boolean hooked(Era125Names names, String type, String hook) {
        for (String[] site : HOOKED) {
            if (site[0].equals(hook) && Era125Members.descends(names, type, site[1], 0)) {
                return true;
            }
        }
        return false;
    }
}
