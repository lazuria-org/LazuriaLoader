package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.hooks.b173.Access;
import net.minecraft.client.render.block.BlockRenderer;

/**
 * 1.2.5's {@code RenderBlocks.uvRotate*} fields, which a mod sets to turn a face's texture: Beta's
 * block renderer has the same rotations (its pistons use them) but keeps them private, so a 1.2.5
 * read or write goes through the loader's accessors.
 */
public final class FaceRotations {
    private FaceRotations() {
    }

    public static int north(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_north(renderer);
    }

    public static void north(BlockRenderer renderer, int rotation) {
        Access.block_renderer_north_set(renderer, rotation);
    }

    public static int south(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_south(renderer);
    }

    public static void south(BlockRenderer renderer, int rotation) {
        Access.block_renderer_south_set(renderer, rotation);
    }

    public static int west(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_west(renderer);
    }

    public static void west(BlockRenderer renderer, int rotation) {
        Access.block_renderer_west_set(renderer, rotation);
    }

    public static int east(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_east(renderer);
    }

    public static void east(BlockRenderer renderer, int rotation) {
        Access.block_renderer_east_set(renderer, rotation);
    }

    public static int top(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_top(renderer);
    }

    public static void top(BlockRenderer renderer, int rotation) {
        Access.block_renderer_top_set(renderer, rotation);
    }

    public static int bottom(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_bottom(renderer);
    }

    public static void bottom(BlockRenderer renderer, int rotation) {
        Access.block_renderer_bottom_set(renderer, rotation);
    }
}
