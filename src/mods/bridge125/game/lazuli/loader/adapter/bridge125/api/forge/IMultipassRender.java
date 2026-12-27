package lazuli.loader.adapter.bridge125.api.forge;

/**
 * Forge 1.2.5's block drawn in more than its own render pass: Beta's chunk compiling asks it for each
 * pass ({@code api/era/Passes}).
 */
public interface IMultipassRender {
    boolean canRenderInPass(int pass);
}
