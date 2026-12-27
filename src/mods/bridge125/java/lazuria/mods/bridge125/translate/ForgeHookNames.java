package lazuria.mods.bridge125.translate;

import java.util.HashMap;
import java.util.Map;

/**
 * Forge 1.2.5's added game methods a mod overrides for the game to call ({@code Block.getBlockDropped},
 * {@code Item.getTextureFile}), by 1.2.5 name and descriptor, with the game class that declares each.
 * Beta's code never calls them; a mod class overriding one is refused until the bridge calls it
 * ({@link Era125Members#forgeHook}).
 */
final class ForgeHookNames {
    private static final String[][] HOOKS = {{"pb", "beginLeavesDecay(Lxd;III)V", "blockStrength(Lxd;Lyw;III)F",
        "blockStrength(Lyw;I)F", "canBeReplacedByLeaves(Lxd;III)Z", "canCreatureSpawn(Lacf;Lxd;III)Z",
        "canHarvestBlock(Lyw;I)Z", "canSilkHarvest(Lxd;Lyw;IIII)Z", "canSustainLeaves(Lxd;III)Z",
        "getBedDirection(Lali;III)I", "getBedSpawnPosition(Lxd;IIILyw;)Luh;",
        "getBlockDropped(Lxd;IIIII)Ljava/util/ArrayList;", "getFireSpreadSpeed(Lxd;IIIII)I",
        "getFlammability(Lali;IIIII)I", "getHardness(I)F", "getLightValue(Lali;III)I",
        "getTileEntity(I)Lkw;", "hasTileEntity(I)Z",
        "isAirBlock(Lxd;III)Z", "isBed(Lxd;IIILacq;)Z", "isBedFoot(Lali;III)Z", "isBlockBurning(Lxd;III)Z",
        "isBlockNormalCube(Lxd;III)Z", "isBlockReplaceable(Lxd;III)Z", "isBlockSolidOnSide(Lxd;IIII)Z",
        "isFireSource(Lxd;IIIII)Z", "isFlammable(Lali;IIIII)Z", "isGenMineableReplaceable(Lxd;III)Z",
        "isLadder(Lxd;III)Z", "isLeaves(Lxd;III)Z", "isWood(Lxd;III)Z", "quantityDropped(IILjava/util/Random;)I",
        "removeBlockByPlayer(Lxd;Lyw;III)Z", "setBedOccupied(Lxd;IIILyw;Z)V",
        "isShearable(Laan;Lxd;III)Z", "onSheared(Laan;Lxd;IIII)Ljava/util/ArrayList;",
        "canBlockCatchFire(Lali;IIII)Z", "getChanceToEncourageFire(Lxd;IIIII)I"},
        {"agy", "getBlockEntity(I)Lkw;"},
        // Item (not isRepairable(): 1.2.5 asks it only to repair in the crafting grid, which Beta lacks)
        {"yr", "getIconIndex(Laan;ILyw;Laan;I)I", "getRenderPasses(I)I", "getStrVsBlock(Laan;Lpb;I)F",
            "onBlockStartBreak(Laan;IIILyw;)Z", "onDroppedByPlayer(Laan;Lyw;)Z",
            "onItemUseFirst(Laan;Lyw;Lxd;IIII)Z", "onLeftClickEntity(Laan;Lyw;Lnn;)Z",
            "onUsingItemTick(Laan;Lyw;I)V", "canEnchantItem(Laan;)Z"},
        // Entity, TileEntity, WorldProvider
        {"nn", "shouldRiderSit()Z"}, {"kw", "canUpdate()Z", "onChunkUnload()V", "onDataPacket(Llg;Lait;)V"},
        {"alb", "getDepartMessage()Ljava/lang/String;", "getMovementFactor()D", "getSaveFolder()Ljava/lang/String;",
            "getWelcomeMessage()Ljava/lang/String;"},
        // rails and minecarts
        {"aez", "canMakeSlopes(Lxd;III)Z", "getBasicRailMetadata(Lali;Lama;III)I", "getRailMaxSpeed(Lxd;Lama;III)F",
            "hasPowerBit(Lxd;III)Z", "isFlexibleRail(Lxd;III)Z", "onMinecartPass(Lxd;Lama;III)V"},
        {"ama", "canBeRidden()Z", "canUseRail()Z", "dropCartAsItem()V", "getCartItem()Laan;",
            "getItemsDropped()Ljava/util/List;", "getMinecartType()I", "isPoweredCart()Z", "isStorageCart()Z",
            "moveMinecartOnRail(III)V", "updateFuel()V", "applyDragAndPushForces()V", "updatePushForces()V"}};

    private static final Map<String, String> OWNERS = new HashMap<>();

    static {
        for (String[] group : HOOKS) {
            for (int i = 1; i < group.length; i++) {
                OWNERS.put(group[i], group[0]);
            }
        }
    }

    private ForgeHookNames() {
    }

    /** The 1.2.5 game class whose Forge hook this is, or {@code null}. */
    static String owner(String member) {
        return OWNERS.get(member);
    }
}
