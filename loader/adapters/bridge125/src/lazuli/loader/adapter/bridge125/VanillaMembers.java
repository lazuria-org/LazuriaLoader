package lazuli.loader.adapter.bridge125;

import java.util.Map;

/**
 * The redirects of 1.2.5 members that its vanilla content (potions, vines, glass bottles, ender
 * pearls) and the mods built on it reach on shared game classes: mobs' health and damage, a player's
 * dropped item and timed item use, biomes by position, potion ingredients. Each goes to the static
 * helper of the bridge's API (keys and helpers as in {@link Era125Members}) that gives it Beta's
 * meaning, or stops the game naming what Beta has no form of (status effects, brewing, enchanting).
 */
final class VanillaMembers {
    private VanillaMembers() {
    }

    static void into(Map<String, String> redirects) {
        // a mob's damage by a DamageSource, its health, the undead and the teleport (api/era/Mobs)
        redirects.put("nn.a(Lmd;I)Z", "Mobs.takeDamage");
        redirects.put("acq.bb()I", "Mobs.health");
        redirects.put("acq.d()I", "Mobs.maxHealth");
        redirects.put("acq.bh()Z", "Mobs.undead");
        redirects.put("acq.b(Lalg;)V", "Mobs.addEffect");
        redirects.put("acq.j(DDD)V", "Mobs.teleport");
        // a player's hunger, a dropped stack, timed item use, abilities and menus Beta lacks (api/era/Players)
        redirects.put("yw.c(F)V", "Players.addFatigue");
        redirects.put("yw.a(Laan;)Lfq;", "Players.dropItem");
        redirects.put("yw.c(Laan;I)V", "Players.useItem");
        redirects.put("yw.aT Lqu;", "Players.abilities");
        redirects.put("yw.a(Lamc;)V", "Players.openBrewingStand");
        redirects.put("yw.c(III)V", "Players.openEnchantingTable");
        // an item's ray from the eyes, potion ingredients and a pass's sprite (api/era/Items, Layers)
        redirects.put("yr.a(Lxd;Lyw;Z)Lpl;", "Items.useTarget");
        redirects.put("yr.b(Ljava/lang/String;)Lyr;", "Items.setPotionIngredient");
        redirects.put("yr.o()Ljava/lang/String;", "Items.potionIngredient");
        redirects.put("yr.p()Z", "Items.isPotionIngredient");
        redirects.put("yr.a(II)I", "Layers.passSprite");
        // the biome at a place and its foliage colour, a block's drop with a fortune (api/era/Worlds, Blocks)
        redirects.put("ali.a(II)Labn;", "Worlds.biome");
        redirects.put("abn.l()I", "Worlds.foliageColor");
        redirects.put("pb.a(ILjava/util/Random;I)I", "Blocks.dropId");
        // Forge's dimension save folder (api/era/Worlds)
        redirects.put("alb.getSaveFolder()Ljava/lang/String;", "Worlds.saveFolder");
        // material setters 1.2.5 builds its materials with, private on Beta (api/era/Materials)
        redirects.put("acn.o()Lacn;", "Materials.translucent");
        redirects.put("acn.f()Lacn;", "Materials.flammable");
        redirects.put("acn.e()Lacn;", "Materials.requiresTool");
        // the block renderer's face rotations a mod sets, private on Beta (api/era/FaceRotations)
        redirects.put("vl.g I", "FaceRotations.north");
        redirects.put("vl.h I", "FaceRotations.south");
        redirects.put("vl.i I", "FaceRotations.west");
        redirects.put("vl.j I", "FaceRotations.east");
        redirects.put("vl.k I", "FaceRotations.top");
        redirects.put("vl.l I", "FaceRotations.bottom");
    }
}
