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
        redirects.put("acq.l(I)V", "Mobs.setHealth");
        // an entity's fire, breath and sprinting (api/era/Mobs)
        redirects.put("nn.e(I)V", "Mobs.setOnFireFor");
        redirects.put("nn.D()V", "Mobs.extinguish");
        redirects.put("nn.Y()I", "Mobs.breath");
        redirects.put("nn.g(I)V", "Mobs.breath");
        redirects.put("nn.W()Z", "Mobs.sprinting");
        redirects.put("nn.d(Z)V", "Mobs.sprinting");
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
        // the block renderer's face rotations a mod sets, private on Beta (api/era/RenderFields)
        redirects.put("vl.g I", "RenderFields.north");
        redirects.put("vl.h I", "RenderFields.south");
        redirects.put("vl.i I", "RenderFields.west");
        redirects.put("vl.j I", "RenderFields.east");
        redirects.put("vl.k I", "RenderFields.top");
        redirects.put("vl.l I", "RenderFields.bottom");
        redirects.put("vl.d I", "RenderFields.forcedSprite");
        redirects.put("l.j Laaw;", "RenderFields.textures");
        // a particle's sprite: 1.2.5's setter of a field Beta keeps protected
        redirects.put("rt.c(I)V", "RenderFields.sprite");
        redirects.put("ahg.a(Laan;)I", "BlockEntities.fuelTime");
        // 1.2.5's light map values and colours drawn as Beta draws light (api/era/Lights, Tesselators)
        redirects.put("adz.b(I)V", "Tesselators.brightness");
        redirects.put("adz.b()V", "Tesselators.begin");
        redirects.put("adz.a(I)V", "Tesselators.begin");
        for (String color : new String[] {"a(FFF)V", "a(FFFF)V", "a(II)V", "a(III)V", "a(IIII)V", "c(I)V"}) {
            redirects.put("adz." + color, "Tesselators.color");
        }
        redirects.put("ali.b(IIII)I", "Lights.color");
        redirects.put("pb.d(Lali;III)I", "Lights.blockColor");
        redirects.put("pb.f(Lali;III)F", "Lights.ambient");
        redirects.put("pb.getLightValue(Lali;III)I", "Lights.lightValue");
        redirects.put("xd.u(III)V", "Lights.checkLight");
        redirects.put("ali.b()I", "Lights.height");
        // a model drawn with the entity being drawn, and its texture size (api/era/EntityModels)
        redirects.put("ho.a(Lnn;FFFFFF)V", "EntityModels.render");
        redirects.put("ho.l I", "EntityModels.textureWidth");
        redirects.put("ho.m I", "EntityModels.textureHeight");
        // Forge's test of a block entity by metadata (api/era/Blocks)
        redirects.put("pb.hasTileEntity(I)Z", "Blocks.hasTileEntity");
        // Forge's replaceable block in the way of a placement (PlacementSites, api/era/Blocks)
        redirects.put("pb.isBlockReplaceable(Lxd;III)Z", "Blocks.replaceable");
        // Forge's smelting recipes by metadata, which Beta's furnace asks (FurnaceSites, api/era/Smelting)
        redirects.put("dy.addSmelting(IILaan;)V", "Smelting.add");
        redirects.put("dy.getSmeltingResult(Laan;)Laan;", "Smelting.result");
        // Forge's item repair flag: Beta's crafting grid repairs nothing (api/era/Items)
        redirects.put("yr.setNoRepair()Lyr;", "Items.setNoRepair");
        industrial(redirects);
    }

    /**
     * The members IndustrialCraft 2 reaches: a player's hunger and status effects, a chunk's centre and
     * biomes, a dimension's ground level, a light update of one kind, a door's placement, a huge
     * mushroom's growth, an item's rarity and multiplayer tag, a food always eaten, the end of a food's
     * use, a menu screen's corner, Forge's fire properties and a block entity's chunk unload.
     */
    private static void industrial(Map<String, String> redirects) {
        redirects.put("yw.aF()Lne;", "Players.hunger");
        redirects.put("acq.b(Laad;)Lalg;", "Mobs.effect");
        redirects.put("acq.m(I)V", "Mobs.removeEffect");
        redirects.put("sj.a()I", "Worlds.centerX");
        redirects.put("sj.b()I", "Worlds.centerZ");
        redirects.put("alb.h()I", "Worlds.groundLevel");
        redirects.put("xd.c(Lwl;III)V", "Lights.updateLight");
        redirects.put("abn.M I", "Biomes.id");
        redirects.put("ack.a(IILrs;)Labn;", "Biomes.inChunk");
        redirects.put("ack.m()[B", "Biomes.ofChunk");
        redirects.put("ack.a([B)V", "Biomes.setOfChunk");
        redirects.put("zs.a(Lxd;IIIILpb;)V", "Items.placeDoor");
        redirects.put("ahx.c(Lxd;IIILjava/util/Random;)Z", "Items.growMushroom");
        redirects.put("yr.f(Laan;)Lfo;", "Items.rarity");
        redirects.put("yr.k()Z", "Items.shareTag");
        redirects.put("amm.t()Lamm;", "Items.alwaysEdible");
        redirects.put("amm.a(IIIF)Lamm;", "Items.foodEffect");
        redirects.put("yr.b(Laan;Lxd;Lyw;)Laan;", "Players.finishUsing");
        redirects.put("gb.e I", "Screens.left");
        redirects.put("gb.f I", "Screens.top");
        redirects.put("pb.setBurnProperties(III)V", "Materials.setBurn");
        redirects.put("kw.onChunkUnload()V", "BlockEntities.chunkUnload");
        redirects.put("pb.isGenMineableReplaceable(Lxd;III)Z", "Blocks.genMineable");
        redirects.put("abn.F F", "Biomes.temperature");
        redirects.put("abn.G F", "Biomes.downfall");
        redirects.put("da.a F", "Items.miningSpeed");
        // protected or public in 1.2.5, which a mod's subclass reads, private on Beta
        redirects.put("gb.a Ltw;", "Screens.itemRenderer");
        redirects.put("yu.b Lio;", "Screens.inventory");
        redirects.put("vl.a Lali;", "RenderFields.world");
        redirects.put("vl.f Z", "RenderFields.faceAlways");
        redirects.put("vl.m Z", "RenderFields.ambientOcclusion");
        redirects.put("net/minecraft/client/Minecraft.F Ljava/io/File;", "Worlds.gameDir");
        redirects.put("da.bV I", "Items.attackDamage");
    }
}
