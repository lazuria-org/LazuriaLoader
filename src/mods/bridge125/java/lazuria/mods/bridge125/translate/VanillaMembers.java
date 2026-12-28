package lazuria.mods.bridge125.translate;

import java.util.Map;
import lazuria.mods.bridge125.sites.FurnaceSites;
import lazuria.mods.bridge125.sites.PlacementSites;

/**
 * The redirects of 1.2.5 members that its vanilla content (potions, vines, glass bottles, ender
 * pearls) and the mods built on it reach on shared game classes: mobs' health and damage, a player's
 * dropped item and timed item use, biomes by position, potion ingredients. Each goes to the static
 * helper of the bridge's API (keys and helpers as in {@link Era125Members}) that gives it Beta's
 * meaning (status effects: api/era/MobEffects), or stops the game naming what Beta has no form of (brewing,
 * enchanting).
 */
final class VanillaMembers {
    private VanillaMembers() {
    }

    static void into(Map<String, String> redirects) {
        // a mob's damage by a DamageSource, its health, the undead and the teleport (api/era/Mobs)
        redirects.put("nn.a(Lmd;I)Z", "Mobs.takeDamage");
        redirects.put("acq.a(Lmd;)V", "Mobs.die");
        redirects.put("acq.bb()I", "Mobs.health");
        redirects.put("acq.d()I", "Mobs.maxHealth");
        redirects.put("acq.bh()Z", "Mobs.undead");
        redirects.put("acq.s()Lbk;", "Mobs.mobType");
        redirects.put("acq.b(Lalg;)V", "MobEffects.addEffect");
        redirects.put("acq.j(DDD)V", "Mobs.teleport");
        redirects.put("acq.l(I)V", "Mobs.setHealth");
        // a mob's youth and an animal's age: Beta has no young mobs (api/era/Mobs)
        redirects.put("acq.bi()Z", "Mobs.isBaby");
        redirects.put("bc.av()I", "Mobs.growingAge");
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
        // whether a door stands open, which a zombie's AI asks before it beats on one (api/era/Blocks)
        redirects.put("acb.h(Lali;III)Z", "Blocks.doorOpen");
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
        redirects.put("adz.b(FFF)V", "Tesselators.normal");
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
        redirects.put("xd.g(IIIII)V", "Worlds.shownEvent");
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
        redirects.put("yr.isRepairable()Z", "Items.isRepairable");
        // a menu screen's own call of its 1.2.5 background method (api/era/Screens)
        redirects.put("gb.a(FII)V", "Screens.drawBackground");
        // an entity renderer's block renderer, private on Beta (api/era/RenderFields)
        redirects.put("um.f Lvl;", "RenderFields.entityBlocks");
        // a short of an entity's synced data (api/era/EntityData)
        redirects.put("aim.b(I)S", "EntityData.getShort");
        // a world storage's folder name (api/era/Worlds)
        redirects.put("akp.d()Ljava/lang/String;", "Worlds.storageName");
        industrial(redirects);
        equivalent(redirects);
        forestry(redirects);
    }

    /**
     * The members Forestry and RedPower Machine reach: a feature's blocks, Forge's armor materials, an item's use
     * length, a stack's tooltip lines and rarity, the language, the version, a text field's focus and keys, eating,
     * clearing status effects, a timed item use, a stackable item's container item and a texture file asked of a
     * block or item as a Forge texture provider.
     */
    private static void forestry(Map<String, String> redirects) {
        redirects.put("li.a(Lxd;IIII)V", "Worlds.featureBlock");
        redirects.put("li.a(Lxd;IIIII)V", "Worlds.featureBlock");
        redirects.put("forge/EnumHelper.addArmorMaterial(Ljava/lang/String;I[II)Lcg;", "ArmorTiers.addArmorMaterial");
        redirects.put("ql.d()[I", "ArmorTiers.baseDurability");
        redirects.put("yr.b(Laan;)I", "Players.useDuration");
        redirects.put("aan.q()Ljava/util/List;", "Tooltips.lines");
        redirects.put("aan.s()Lfo;", "Tooltips.rarity");
        redirects.put("adn.c()Ljava/lang/String;", "Screens.languageCode");
        redirects.put("net/minecraft/client/Minecraft.C()Ljava/lang/String;", "Worlds.version");
        redirects.put("agu.j()Z", "Screens.fieldFocused");
        redirects.put("agu.a(CI)Z", "Screens.fieldKey");
        redirects.put("yw.a(Z)Z", "Players.canEat");
        redirects.put("acq.bf()V", "MobEffects.clearEffects");
        redirects.put("yw.aj()Z", "Players.usingItem");
        redirects.put("yw.am()V", "Players.stopUsing");
        redirects.put("ama.getItemsDropped()Ljava/util/List;", "Items.cartDrops");
        redirects.put("pb.isAirBlock(Lxd;III)Z", "Blocks.airBlock");
        redirects.put("pb.isBlockNormalCube(Lxd;III)Z", "Blocks.normalCubeAt");
        redirects.put("yr.a(Lyr;)Lyr;", "Menus.containerItem");
        redirects.put("forge/ITextureProvider.getTextureFile()Ljava/lang/String;", "Textures.provided");
    }

    /**
     * The members Equivalent Exchange 2 reaches: a player's experience (api/era/Experience), status effects and air
     * speed, its hunger as a field, a key binding held, the creative flag, item stack tags compared, an item's
     * colour, and Forge's sound pool.
     */
    private static void equivalent(Map<String, String> redirects) {
        redirects.put("yw.aU I", "Experience.level");
        redirects.put("yw.aW F", "Experience.progress");
        redirects.put("yw.aV I", "Experience.total");
        redirects.put("yw.i(I)V", "Experience.add");
        redirects.put("yw.j(I)V", "Experience.removeLevels");
        redirects.put("yw.aE()I", "Experience.nextLevel");
        redirects.put("yw.as Lne;", "Players.hunger");
        redirects.put("acq.a(Laad;)Z", "MobEffects.hasEffect");
        redirects.put("acq.e(Lalg;)V", "Mobs.effectEnded");
        redirects.put("acq.bu F", "Mobs.airSpeed");
        redirects.put("afu.e Z", "Screens.keyPressed");
        redirects.put("ki.h()Z", "Players.creativeInventory");
        redirects.put("aan.a(Laan;Laan;)Z", "ItemStacks.tagsEqual");
        redirects.put("yr.b(II)I", "Layers.color");
        redirects.put("sd.getSoundsPool()Lzo;", "SoundPools.pool");
        redirects.put("zo.addSound(Ljava/lang/String;Ljava/net/URL;)Lub;", "SoundPools.add");
    }

    /**
     * The members IndustrialCraft 2 reaches: a player's hunger and status effects, a chunk's centre and
     * biomes, a dimension's ground level, a light update of one kind, a door's placement, a huge
     * mushroom's growth, an item's rarity and multiplayer tag, a food always eaten, the end of a food's
     * use, a menu screen's corner, Forge's fire properties and a block entity's chunk unload.
     */
    private static void industrial(Map<String, String> redirects) {
        redirects.put("yw.aF()Lne;", "Players.hunger");
        redirects.put("acq.b(Laad;)Lalg;", "MobEffects.effect");
        redirects.put("acq.m(I)V", "MobEffects.removeEffect");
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
        redirects.put("abn.a [Labn;", "Biomes.list");
        redirects.put("da.a F", "Items.miningSpeed");
        // protected or public in 1.2.5, which a mod's subclass reads, private on Beta
        redirects.put("gb.a Ltw;", "Screens.itemRenderer");
        redirects.put("yu.b Lio;", "Screens.inventory");
        redirects.put("vl.a Lali;", "RenderFields.world");
        redirects.put("vl.f Z", "RenderFields.faceAlways");
        redirects.put("vl.m Z", "RenderFields.ambientOcclusion");
        redirects.put("net/minecraft/client/Minecraft.F Ljava/io/File;", "Worlds.gameDir");
        redirects.put("da.bV I", "Items.attackDamage");
        redirects.put("aar.a(Ljava/lang/String;)V", "RenderFields.bind");
    }
}
