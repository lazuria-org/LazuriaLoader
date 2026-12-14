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

    /** The chunk's compiling ended. */
    public static void end() {
        pass = -1;
    }

    /** The pass being compiled, else -1. */
    public static int current() {
        return pass;
    }
}
