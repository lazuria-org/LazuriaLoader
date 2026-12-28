package lazuria.mods.bridge125.translate;

import java.util.Map;

/**
 * The redirects of the 1.2.5 members Thaumcraft reaches on shared game classes: the world's moon, snow, nearest
 * player and villages and a dimension's surface; the math helper's clamps and fast floor; enchantments on stacks and
 * the enchantability of items and tool tiers; an arrow's shooter, damage and knockback; a player's inventory test,
 * speeds, timed use and stopped use; the font height, field of view, perspective, enchanting font, a particle's
 * colour and a menu's button click; and Forge's item {@code canRepair} field. Keys and helpers as in
 * {@link Era125Members}.
 */
public final class ThaumcraftMembers {
    private ThaumcraftMembers() {
    }

    static void into(Map<String, String> redirects) {
        String[][] members = {{"xd.d(F)I", "Skies.moonPhase"}, {"xd.t(III)Z", "Skies.canSnowFall"},
            {"xd.b(Lnn;D)Lyw;", "Skies.nearestPlayerToAttack"}, {"xd.A Lln;", "Skies.villages"},
            {"alb.e()Z", "Skies.isNatural"},
            {"gk.a(FFF)F", "Maths.clamp"}, {"gk.a(III)I", "Maths.clamp"}, {"gk.b(D)I", "Maths.fastFloor"},
            {"aan.t()Z", "Enchants.isEnchantable"}, {"aan.a(Ljt;I)V", "Enchants.addEnchantment"},
            {"aan.u()Z", "Enchants.hasEnchantments"}, {"aan.p()Lno;", "Enchants.getEnchantments"},
            {"aan.l()I", "Enchants.useDuration"}, {"yr.b()I", "Enchants.enchantability"}, {"uk.e()I", "Enchants.tier"},
            {"nm.c Lnn;", "Arrows.shooter"}, {"nm.d Z", "Arrows.critical"}, {"nm.b(D)V", "Arrows.setDamage"},
            {"nm.n()D", "Arrows.getDamage"}, {"nm.b(I)V", "Arrows.setPunchLevel"},
            {"aak.e(I)Z", "Players.contains"}, {"yw.aX F", "Players.groundSpeed"}, {"yw.aY F", "Players.airSpeed"},
            {"acq.ax I", "moves/Walk.jumpTicks"},
            {"yr.onUsingItemTick(Laan;Lyw;I)V", "Players.usingTick"},
            {"yr.a(Laan;Lxd;Lyw;I)V", "Players.stopUsing"},
            {"nl.b I", "Views.fontHeight"}, {"hu.N F", "Views.fov"}, {"hu.E I", "Views.perspective"},
            {"net/minecraft/client/Minecraft.r Lnl;", "Views.enchantingFont"}, {"rt.b(FFF)V", "Views.setColor"},
            {"ki.a(II)V", "Menus.clickMenuButton"}, {"yr.canRepair Z", "Items.canRepair"}};
        for (String[] member : members) {
            redirects.put(member[0], member[1]);
        }
    }
}
