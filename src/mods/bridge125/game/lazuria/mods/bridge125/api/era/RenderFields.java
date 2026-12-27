package lazuria.mods.bridge125.api.era;

import lazuria.hooks.b173.Access;
import net.minecraft.client.render.block.BlockRenderer;

/**
 * Renderer fields 1.2.5 makes public and Beta keeps private, so a 1.2.5 read or write goes through
 * the loader's accessors: {@code RenderBlocks.uvRotate*}, which a mod sets to turn a face's texture
 * (Beta's pistons use the same rotations), {@code overrideBlockTexture}, the world renderer's
 * texture manager, and a particle's sprite.
 */
public final class RenderFields {
    private RenderFields() {
    }

    public static int forcedSprite(BlockRenderer renderer) {
        return (Integer) Access.block_renderer_forced_sprite(renderer);
    }

    public static void forcedSprite(BlockRenderer renderer, int sprite) {
        Access.block_renderer_forced_sprite_set(renderer, sprite);
    }

    public static net.minecraft.client.render.texture.TextureManager textures(
            net.minecraft.client.render.world.WorldRenderer renderer) {
        return (net.minecraft.client.render.texture.TextureManager) Access.world_renderer_textures(renderer);
    }

    /** 1.2.5's {@code RenderBlocks.blockAccess}, {@code renderAllFaces}, {@code enableAO}: private on Beta. */
    public static net.minecraft.world.WorldView world(BlockRenderer renderer) {
        return (net.minecraft.world.WorldView) Access.block_renderer_world(renderer);
    }

    public static void world(BlockRenderer renderer, net.minecraft.world.WorldView world) {
        Access.block_renderer_world_set(renderer, world);
    }

    public static boolean faceAlways(BlockRenderer renderer) {
        return (Boolean) Access.block_renderer_face_always(renderer);
    }

    public static void faceAlways(BlockRenderer renderer, boolean always) {
        Access.block_renderer_face_always_set(renderer, always);
    }

    public static boolean ambientOcclusion(BlockRenderer renderer) {
        return (Boolean) Access.block_renderer_ambient_occlusion(renderer);
    }

    public static void ambientOcclusion(BlockRenderer renderer, boolean on) {
        Access.block_renderer_ambient_occlusion_set(renderer, on);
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

    /** 1.2.5's {@code EntityFX.setParticleTextureIndex}: Beta has the particle's sprite field, protected, and no setter. */
    public static void sprite(net.minecraft.client.entity.particle.Particle particle, int sprite) {
        Access.particle_sprite_set(particle, sprite);
    }

    public static void spriteSuper(net.minecraft.client.entity.particle.Particle particle, int sprite) {
        sprite(particle, sprite);
    }

    /** The renderer of a block entity, or none once its block is gone ({@code GoneEntitySite}). */
    public static net.minecraft.client.render.block.entity.BlockEntityRenderer unlessGone(
            net.minecraft.client.render.block.entity.BlockEntityRenderer renderer,
            net.minecraft.block.entity.BlockEntity entity) {
        return entity != null && entity.isRemoved() ? null : renderer;
    }

    /**
     * 1.2.5's {@code TileEntitySpecialRenderer.bindTextureByName}: binds nothing while the one dispatcher has no
     * texture manager, as before the first world frame, when Extra Bees draws its machines in the hotbar; Beta's fails there.
     */
    public static void bind(net.minecraft.client.render.block.entity.BlockEntityRenderer renderer, String path) {
        net.minecraft.client.render.texture.TextureManager textures =
                net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher.INSTANCE.textureManager;
        if (textures != null) {
            textures.bind(textures.load(path));
        }
    }

    public static void bindSuper(net.minecraft.client.render.block.entity.BlockEntityRenderer renderer, String path) {
        bind(renderer, path);
    }

    private static java.lang.reflect.Field blocks;

    /** 1.2.5's protected {@code Render.renderBlocks}: Beta's entity renderer keeps its block renderer private. */
    public static synchronized net.minecraft.client.render.block.BlockRenderer entityBlocks(
            net.minecraft.client.render.entity.EntityRenderer renderer) {
        try {
            if (blocks == null) {
                for (java.lang.reflect.Field field
                        : net.minecraft.client.render.entity.EntityRenderer.class.getDeclaredFields()) {
                    if (field.getType() == net.minecraft.client.render.block.BlockRenderer.class) {
                        field.setAccessible(true);
                        blocks = field;
                    }
                }
            }
            return (net.minecraft.client.render.block.BlockRenderer) blocks.get(renderer);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException("1.2.5 bridge: an entity renderer's block renderer", error);
        }
    }
}
