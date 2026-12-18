package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.forge.IMultipassRender;
import net.minecraft.block.Block;

/**
 * Forge 1.2.5's render passes of a chunk. While 1.2.5 mods are installed Beta's chunk compiling asks
 * {@link #layer} for each block instead of its render layer (the loader's {@code RenderSites}), and
 * the pass being compiled is Forge's {@code getRenderPass()}; -1 outside chunk compiling.
 */
public final class Passes {
    private static int pass = -1;

    private Passes() {
    }

    /**
     * The layer Beta compares with the pass: an {@link IMultipassRender} block answers the pass when
     * it draws in it, else a later one; any other block its own layer.
     */
    public static int layer(Block block, int current) {
        pass = current;
        if (block instanceof IMultipassRender) {
            return ((IMultipassRender) block).canRenderInPass(current) ? current : current + 1;
        }
        return block.getRenderLayer();
    }

    /**
     * The layer a jar-mod's Forge for Beta reads, only to learn whether a later pass is needed: the block's own, as
     * Forge 1.2.5 reads it there.
     */
    public static int ownLayer(Block block, int current) {
        pass = current;
        return block.getRenderLayer();
    }

    /**
     * Whether a block draws in the pass, where Forge for Beta asks: an {@link IMultipassRender} block of a 1.2.5 mod
     * answers for itself ({@code forge}, the answer for Beta's own interface, knows it by its render layer alone:
     * Thaumcraft's apparatus drew in the second pass only, which holds the crucible's liquid).
     */
    public static boolean draws(Block block, int current, boolean forge) {
        return block instanceof IMultipassRender ? ((IMultipassRender) block).canRenderInPass(current) : forge;
    }

    /** The chunk's compiling ended. */
    public static void end() {
        pass = -1;
    }

    /** The pass being compiled, else -1. */
    public static int current() {
        return pass;
    }
}
