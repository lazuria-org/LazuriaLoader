package lazuli.loader.adapter.bridge125.api.forge;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.era.ItemModels;
import lazuli.loader.adapter.bridge125.api.era.Passes;
import lazuli.loader.adapter.bridge125.api.era.Textures;

/**
 * Forge 1.2.5's client members the bridge provides: texture files, item renderers, highlight
 * handlers, the render pass and the version check. The rest are refused until the bridge calls them.
 */
public final class MinecraftForgeClient {
    /** The window title Forge compares a mod's expected version with. */
    static final String TITLE = "Minecraft 1.2.5";

    private static final List<IHighlightHandler> HIGHLIGHT_HANDLERS = new CopyOnWriteArrayList<>();

    private MinecraftForgeClient() {
    }

    /** A handler asked before Beta draws the highlight of the block looked at ({@code ForgeEvents}). */
    public static void registerHighlightHandler(IHighlightHandler handler) {
        HIGHLIGHT_HANDLERS.add(handler);
    }

    /**
     * A sound handler: Beta loaded its sounds before the mods load, so the handler hears
     * {@code onLoadSoundSettings} at once and adds its sounds to the pool Beta plays from. The bridge asks
     * none of the play methods: a handler whose class answers one itself (not {@code SoundHandlerAdaptor}'s
     * answer, the sound as asked) stops the game, naming it, as it would play differently.
     */
    public static void registerSoundHandler(ISoundHandler handler) {
        for (java.lang.reflect.Method method : ISoundHandler.class.getMethods()) {
            Class<?> answers;
            try {
                answers = handler.getClass().getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass();
            } catch (NoSuchMethodException error) {
                throw new IllegalStateException(error);
            }
            boolean plays = method.getName().startsWith("onPlay") || method.getName().equals("onSetupAudio");
            if (plays && answers != lazuli.loader.adapter.bridge125.api.forge.adaptors.SoundHandlerAdaptor.class) {
                throw new IllegalStateException("1.2.5 bridge: the sound handler " + handler.getClass().getName()
                        + " answers " + method.getName() + ", which the 1.2.5 bridge does not ask yet");
            }
        }
        net.minecraft.client.Minecraft game = ModLoader.getMinecraftInstance();
        if (game != null && game.soundEngine != null) {
            handler.onLoadSoundSettings(game.soundEngine);
        }
    }

    /** The highlight handlers, in the order they were registered. */
    public static List<IHighlightHandler> highlightHandlers() {
        return HIGHLIGHT_HANDLERS;
    }

    /** The render pass of the chunk being compiled, else -1 ({@code api/era/Passes}). */
    public static int getRenderPass() {
        return Passes.current();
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

    /** Binds the terrain again, ending a render context {@link #bindTexture(String, int)} began. */
    public static void unbindTexture() {
        lazuli.loader.adapter.bridge125.api.era.RenderContexts.unbind();
    }

    /** Draws on from the file and subid's render context ({@code api/era/RenderContexts}). */
    public static void bindTexture(String file, int subid) {
        lazuli.loader.adapter.bridge125.api.era.RenderContexts.bind(file, subid);
    }

    /** A handler told before and after the blocks of a file and subid are drawn. */
    public static void registerRenderContextHandler(String file, int subid, IRenderContextHandler handler) {
        lazuli.loader.adapter.bridge125.api.era.RenderContexts.register(file, subid, handler);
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
