package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lazuli.loader.adapter.bridge125.api.forge.IRenderContextHandler;
import net.minecraft.block.Block;
import net.minecraft.client.render.vertex.Tesselator;

/**
 * Forge 1.2.5's texture switches while a mod draws: {@code MinecraftForgeClient.bindTexture(file[, subid])},
 * {@code unbindTexture()}, and {@code ForgeHooksClient.beforeBlockRender} and {@code afterBlockRender} around a block
 * drawn from its own file. Forge draws a chunk's blocks of each file and subid apart; on Beta the tesselator draws
 * what it holds under the texture bound so far, the new one is bound, and drawing goes on, as {@code Textures}
 * draws a chunk's block of its own file. A file and subid's render context handler is told before its blocks are
 * drawn and after.
 */
public final class RenderContexts {
    private static final Map<String, IRenderContextHandler> HANDLERS = new ConcurrentHashMap<>();
    private static IRenderContextHandler active;

    private RenderContexts() {
    }

    public static void register(String file, int subid, IRenderContextHandler handler) {
        HANDLERS.put(file + "#" + subid, handler);
    }

    /** {@code bindTexture(file, subid)}: the file bound, its handler told it begins. */
    public static void bind(String file, int subid) {
        switchTo(file, HANDLERS.get(file + "#" + subid));
        switched = true;
    }

    /**
     * {@code unbindTexture()}: back to the terrain, the same way when a {@link #bind} switched; after a plain
     * {@code bindTexture(file)} the terrain is only bound again, as before render contexts.
     */
    public static void unbind() {
        if (switched) {
            switchTo(Textures.TERRAIN, null);
            switched = false;
        } else {
            Textures.bind(Textures.TERRAIN);
        }
    }

    /** Whether the texture bound now came from {@link #bind}. */
    private static boolean switched;

    /** Forge's {@code beforeBlockRender(block, renderer)}: a block of its own file switches to it. */
    public static void beforeBlock(Block block) {
        String file = Textures.block(block);
        if (!Textures.TERRAIN.equals(file)) {
            switchTo(file, null);
        }
    }

    /** Forge's {@code afterBlockRender(block, renderer)}: back to the terrain after such a block. */
    public static void afterBlock(Block block) {
        if (!Textures.TERRAIN.equals(Textures.block(block))) {
            switchTo(Textures.TERRAIN, null);
        }
    }

    private static synchronized void switchTo(String file, IRenderContextHandler handler) {
        Tesselator tesselator = Tesselator.INSTANCE;
        boolean drawing = (Boolean) lazuli.loader.hooks.b173.Access.tesselator_tesselating(tesselator);
        if (drawing) {
            tesselator.end();
        }
        if (active != null) {
            active.afterRenderContext();
        }
        active = handler;
        Textures.bind(file);
        if (handler != null) {
            handler.beforeRenderContext();
        }
        if (drawing) {
            tesselator.begin();
        }
    }
}
