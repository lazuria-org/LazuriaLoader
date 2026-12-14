package lazuli.loader.adapter.bridge125.api.forge;

/**
 * Forge 1.2.5's render context handler ({@link MinecraftForgeClient#registerRenderContextHandler}): told before and
 * after the blocks of its texture file and subid are drawn ({@code api/era/RenderContexts}).
 */
public interface IRenderContextHandler {
    void beforeRenderContext();

    void afterRenderContext();
}
