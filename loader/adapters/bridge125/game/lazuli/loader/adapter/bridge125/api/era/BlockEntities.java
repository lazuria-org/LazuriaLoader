package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;

/**
 * 1.2.5's block entity members Beta lacks, where Beta keeps no state for them. A 1.2.5 block entity
 * caches its block and metadata, and a chest its neighbours and the players looking into it; Beta's
 * read the world each time and count no viewers.
 */
public final class BlockEntities {
    private BlockEntities() {
    }

    /** 1.2.5's {@code updateContainingBlockInfo()}: forgets the cached block; Beta caches none. */
    public static void forgetBlock(BlockEntity entity) {
    }

    public static void forgetBlockSuper(BlockEntity entity) {
    }

    /** 1.2.5's {@code checkForAdjacentChests()}: finds the chest's neighbours; Beta's chest finds them as drawn. */
    public static void findNeighbours(ChestBlockEntity chest) {
    }

    public static void findNeighboursSuper(ChestBlockEntity chest) {
    }

    /**
     * 1.2.5's {@code numUsingPlayers} of a chest: Beta counts none. In single player the only player
     * is the one acting, who has no chest open meanwhile, so 1.2.5 would count none as well.
     */
    public static int viewers(ChestBlockEntity chest) {
        return 0;
    }
}
