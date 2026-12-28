package lazuria.mods.bridge125.api;

import net.minecraft.block.Block;

/**
 * The numbers of a 1.2.5 mod that keeps them in a file format of its own (rule {@code ids.era125-own-file},
 * docs/resolver/ids.md, "Ids"). Equivalent Exchange asked for blocks 175 to 179 whatever held them: beside the Aether its
 * stones, chests and torches took the place of the Aether's logs, planks, leaves and saplings.
 */
public final class OwnFiles {
    /** The block numbers such files hold, as a Forge configuration knows its own. */
    private static final boolean[] CLAIMED = new boolean[Block.BY_ID.length];

    private OwnFiles() {
    }

    /**
     * The number a name the file does not hold yet gets: with several ecosystems a block's ({@code BlockEEStone}) and an
     * item's ({@code ItemPhilStone}, less 256) are chosen by {@link Ids}; any other setting keeps its default.
     */
    public static int number(String name, int wanted) {
        if (!Ids.shared() || wanted <= 0) {
            return wanted;
        }
        if (name.startsWith("Block")) {
            int given = Ids.newBlock(name, wanted, CLAIMED);
            CLAIMED[given] = true;
            return given;
        }
        return name.startsWith("Item") ? Ids.newItem(name, wanted) : wanted;
    }
}
