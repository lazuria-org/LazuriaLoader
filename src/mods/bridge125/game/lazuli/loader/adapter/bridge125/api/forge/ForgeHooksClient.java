package lazuli.loader.adapter.bridge125.api.forge;

import lazuli.loader.adapter.bridge125.api.era.Textures;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/** Forge 1.2.5's client hooks a mod calls itself: the texture file a block or item draws from. */
public final class ForgeHooksClient {
    private ForgeHooksClient() {
    }

    /** The file {@code o} draws from: a block's or item's own, a texture provider's, else {@code fallback}. */
    public static String getTexture(String fallback, Object o) {
        if (o instanceof Block) {
            return Textures.block((Block) o);
        } else if (o instanceof Item) {
            return Textures.item((Item) o);
        }
        return o instanceof ITextureProvider ? ((ITextureProvider) o).getTextureFile() : fallback;
    }

    /** Before a block a mod draws itself: a block of its own file switches to it ({@code api/era/RenderContexts}). */
    public static void beforeBlockRender(Block block, net.minecraft.client.render.block.BlockRenderer renderer) {
        lazuli.loader.adapter.bridge125.api.era.RenderContexts.beforeBlock(block);
    }

    /** After such a block: back to the terrain. */
    public static void afterBlockRender(Block block, net.minecraft.client.render.block.BlockRenderer renderer) {
        lazuli.loader.adapter.bridge125.api.era.RenderContexts.afterBlock(block);
    }

    /** Binds the file a block, item or texture provider draws from; anything else leaves the binding. */
    public static void overrideTexture(Object o) {
        if (o instanceof Block || o instanceof Item || o instanceof ITextureProvider) {
            Textures.bind(getTexture(null, o));
        }
    }
}
