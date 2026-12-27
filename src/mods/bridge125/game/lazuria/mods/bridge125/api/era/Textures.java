package lazuria.mods.bridge125.api.era;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import lazuria.mods.bridge125.api.ModLoader;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.block.BlockRenderer;
import net.minecraft.client.render.vertex.Tesselator;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's texture files. Forge gives each block and item a texture file, {@code /terrain.png}
 * and {@code /gui/items.png} unless {@code setTextureFile} or a mod class's own
 * {@code getTextureFile} says otherwise; a block item uses its block's. The loader's patch of Beta's
 * renderers ({@code TextureSites}) asks {@link #file} which file to bind and draws a chunk's blocks
 * through {@link #tesselate}.
 */
public final class Textures {
    public static final String TERRAIN = "/terrain.png";
    public static final String ITEMS = "/gui/items.png";
    private static final Map<Object, String> SET = new IdentityHashMap<>();
    private static final Map<Class<?>, Method> OWN = new HashMap<>();
    private static final Method NONE;

    static {
        try {
            NONE = Object.class.getMethod("toString");
        } catch (NoSuchMethodException error) {
            throw new IllegalStateException(error);
        }
    }

    private Textures() {
    }

    /** {@code Block.getTextureFile()}: the block class's own answer, else Forge's default. */
    public static String block(Block block) {
        String own = own(block);
        return own != null ? own : blockSuper(block);
    }

    public static String blockSuper(Block block) {
        String set = SET.get(block);
        return set != null ? set : KINDS.computeIfAbsent(block.getClass(), type -> Vanilla.ownKind(block)) ? Vanilla.TERRAIN : TERRAIN;
    }

    /** Whether a class of blocks is of 1.2.5's own kinds, whose sprites are on 1.2.5's sheet. */
    private static final Map<Class<?>, Boolean> KINDS = new java.util.concurrent.ConcurrentHashMap<>();

    /** {@code Item.getTextureFile()}: a block item answers with its block's file. */
    public static String item(Item item) {
        if (item.id < Block.BY_ID.length && Block.BY_ID[item.id] != null) {
            return block(Block.BY_ID[item.id]);
        }
        String own = own(item);
        return own != null ? own : itemSuper(item);
    }

    /**
     * Forge's {@code ITextureProvider.getTextureFile()}: Forge's blocks and items are texture providers, Beta's
     * are not, so a block or item answers as {@link #block} or {@link #item} does.
     */
    public static String provided(lazuria.mods.bridge125.api.forge.ITextureProvider provider) {
        Object asked = provider; // a Beta block or item, which the verifier lets through as the interface
        return asked instanceof Block ? block((Block) asked) : asked instanceof Item ? item((Item) asked)
                : provider.getTextureFile();
    }

    /** {@code o instanceof ITextureProvider}: Forge's blocks and items are texture providers, so Beta's are too. */
    public static boolean isProvider(Object o) {
        return o instanceof Block || o instanceof Item
                || o instanceof lazuria.mods.bridge125.api.forge.ITextureProvider;
    }

    /**
     * {@code (ITextureProvider) o}: a block or item passes as one, as in Forge (Railcraft's tank cart draws its
     * liquid's block from its file); anything else fails the cast as it would.
     */
    public static Object asProvider(Object o) {
        if (o != null && !isProvider(o)) {
            throw new ClassCastException(o.getClass().getName() + " cannot be cast to forge.ITextureProvider");
        }
        return o;
    }

    public static String itemSuper(Item item) {
        if (item.id < Block.BY_ID.length && Block.BY_ID[item.id] != null) {
            return block(Block.BY_ID[item.id]);
        }
        String set = SET.get(item);
        return set != null ? set : ITEMS;
    }

    public static void setBlock(Block block, String file) {
        SET.put(block, file);
    }

    public static void setBlockSuper(Block block, String file) {
        SET.put(block, file);
    }

    /** What blocks set as Forge's {@code Block.isDefaultTexture} themselves. */
    private static final Map<Object, Boolean> DEFAULTS = new IdentityHashMap<>();

    /**
     * Forge's {@code Block.isDefaultTexture}: whether the block draws from Beta's terrain sheet, as it does until
     * it names a file of its own, unless it set the field itself (Immibis Core's blocks).
     */
    public static synchronized boolean defaultTexture(Block block) {
        Boolean set = DEFAULTS.get(block);
        return set != null ? set : !SET.containsKey(block);
    }

    public static synchronized void defaultTexture(Block block, boolean value) {
        DEFAULTS.put(block, value);
    }

    public static void setItem(Item item, String file) {
        SET.put(item, file);
    }

    public static void setItemSuper(Item item, String file) {
        SET.put(item, file);
    }

    /** The file to bind in place of Beta's {@code fallback} for the item or block with this id. */
    public static String file(String fallback, int id) {
        if (id >= 0 && id < Block.BY_ID.length && Block.BY_ID[id] != null) {
            return block(Block.BY_ID[id]);
        }
        if (id >= 0 && id < Item.BY_ID.length && Item.BY_ID[id] != null) {
            return item(Item.BY_ID[id]);
        }
        return fallback;
    }

    /** {@code client.texture-file}: the file the item or block with this id is drawn from; null for neither. */
    public static String named(int id) {
        return file(null, id);
    }

    public static String file(String fallback, ItemStack stack) {
        return stack == null ? fallback : file(fallback, stack.id);
    }

    public static String file(String fallback, ItemEntity entity) {
        return file(fallback, entity.item);
    }

    /**
     * A chunk's tesselation of one block. A block with its own file is drawn alone: what the chunk
     * has so far is drawn under the terrain, the block under its file, and the chunk goes on
     * under the terrain. The chunk's display list records the texture changes. Beta paints a grass side over
     * picture 3, which is the grass block's in the terrain alone: another file's third picture stays as it is.
     */
    public static boolean tesselate(BlockRenderer renderer, Block block, int x, int y, int z) {
        String file = block(block);
        if (TERRAIN.equals(file)) {
            return renderer.tesselateInWorld(block, x, y, z);
        }
        Tesselator tesselator = Tesselator.INSTANCE;
        tesselator.end();
        bind(file);
        tesselator.begin();
        boolean grass = BlockRenderer.fancyGraphics;
        BlockRenderer.fancyGraphics = false;
        boolean drawn;
        try {
            drawn = renderer.tesselateInWorld(block, x, y, z);
        } finally {
            BlockRenderer.fancyGraphics = grass;
        }
        tesselator.end();
        bind(TERRAIN);
        tesselator.begin();
        return drawn;
    }

    /** Binds a texture file, loading it on first use. */
    public static void bind(String file) {
        Minecraft game = ModLoader.getMinecraftInstance();
        game.textureManager.bind(game.textureManager.load(file));
    }

    /** Loads the files of the blocks and items that have their own, so no chunk loads one. */
    public static void preload() {
        Minecraft game = ModLoader.getMinecraftInstance();
        for (Block block : Block.BY_ID) {
            if (block != null && !TERRAIN.equals(block(block))) {
                game.textureManager.load(block(block));
            }
        }
        for (Item item : Item.BY_ID) {
            if (item != null && !ITEMS.equals(item(item)) && !TERRAIN.equals(item(item))) {
                game.textureManager.load(item(item));
            }
        }
    }

    /**
     * The receiver class's own public {@code getTextureFile()}, which only a mod class declares; none when its class
     * only names {@code ITextureProvider} and leaves the method to Forge's {@code Block} or {@code Item}.
     */
    private static String own(Object receiver) {
        Method method = OWN.get(receiver.getClass());
        if (method == null) {
            try {
                method = receiver.getClass().getMethod("getTextureFile");
                // an ITextureProvider that leaves it to Forge's Block or Item, which Beta's lack: Forge's default
                method = java.lang.reflect.Modifier.isAbstract(method.getModifiers()) ? NONE : method;
            } catch (NoSuchMethodException none) {
                method = NONE;
            }
            OWN.put(receiver.getClass(), method);
        }
        if (method == NONE) {
            return null;
        }
        try {
            return (String) method.invoke(receiver);
        } catch (IllegalAccessException | InvocationTargetException error) {
            throw new IllegalStateException("1.2.5 bridge: getTextureFile of " + receiver, error);
        }
    }
}
