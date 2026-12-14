package lazuli.loader.adapter.bridge125.api.forge;

import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.era.ItemModels;
import lazuli.loader.adapter.bridge125.api.era.Textures;

/**
 * Forge 1.2.5's client members the bridge provides: texture files, item renderers and the version
 * check. The rest (render and highlight handlers) are refused until the bridge calls them.
 */
public final class MinecraftForgeClient {
    /** The window title Forge compares a mod's expected version with. */
    static final String TITLE = "Minecraft 1.2.5";

    private MinecraftForgeClient() {
    }

    /** Loads a texture file now, so no chunk has to load it while it is drawn. */
    public static void preloadTexture(String file) {
        ModLoader.getMinecraftInstance().textureManager.load(file);
    }

    /** Binds a texture file for the mod's own drawing. */
    public static void bindTexture(String file) {
        Textures.bind(file);
    }

    /** The item's renderer, which Beta's item drawing asks first ({@code api/era/ItemModels}). */
    public static void registerItemRenderer(int id, IItemRenderer renderer) {
        ItemModels.register(id, renderer);
    }

    /** The renderer registered for the stack's item that handles {@code type}, else {@code null}. */
    public static IItemRenderer getItemRenderer(net.minecraft.item.ItemStack stack, IItemRenderer.ItemRenderType type) {
        return ItemModels.of(stack, type);
    }

    /** Binds the terrain again. */
    public static void unbindTexture() {
        Textures.bind(Textures.TERRAIN);
    }

    /**
     * Stops the game, as Forge does, unless the mod expects the 1.2.5 the bridge stands in for;
     * {@code %version%} in the message names it.
     */
    public static void checkMinecraftVersion(String version, String message) {
        if (!TITLE.equals(version)) {
            MinecraftForge.killMinecraft("Minecraft Forge", message.replace("%version%", TITLE));
        }
    }
}
