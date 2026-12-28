package lazuria.mods.bridge125.api;

import lazuria.core.KeptOut;
import net.minecraft.block.Block;
import net.minecraft.world.World;

/**
 * 1.2.5's own blocks give way in the world to Beta's ({@code BetaContent}; docs/reference/bridge-125.md, "Beta's own
 * content"): a mod's generator or mob that sets one leaves what Beta has in its place.
 */
public final class BetaBlocks {
    /** The class of the stone a 1.2.5 silverfish hides in, by its intermediary name. */
    private static final String SILVERFISH = "C_42856767";

    private BetaBlocks() {
    }

    /**
     * A block was set in the world: one of 1.2.5's own gives way to Beta's, or to air. The block that stands there is
     * asked, not the one that was told: stairs tell the block they are made of.
     */
    public static void stood(World world, int x, int y, int z) {
        int id = KeptOut.none() ? 0 : world.getBlock(x, y, z);
        if (id == 0 || !KeptOut.contains(id)) {
            return;
        }
        String name = String.valueOf(Block.BY_ID[id].getTranslationKey()); // a portal has none
        int beta = 0;
        if (name.equals("tile.stonebricksmooth")) {
            beta = world.getBlockMetadata(x, y, z) == 1 ? 48 : 4; // cobblestone, mossy or not
        } else if (name.equals("tile.mycel")) {
            beta = 3; // dirt
        } else if (name.equals("tile.melon")) {
            beta = 86; // a pumpkin
        } else if (Block.BY_ID[id].getClass().getName().endsWith(SILVERFISH)) { // it has no name
            beta = world.getBlockMetadata(x, y, z) == 1 ? 4 : 1; // what the silverfish crept into: cobblestone or stone
        }
        world.setBlock(x, y, z, beta);
    }
}
