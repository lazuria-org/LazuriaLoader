package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;
import lazuria.hooks.b173.Access;
import lazuria.api.Registries;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.Language;

/**
 * The static 1.2.5 ModLoader API, relocated, on Beta 1.7.3. Each method does what ModLoader 1.2.5
 * did, through the Beta game's own registries: Beta has the same crafting, smelting and language
 * tables, so a recipe or a name a 1.2.5 mod adds behaves as it does in a Beta ModLoader mod. A 1.2.5
 * mod that calls a ModLoader method missing here is refused before it loads.
 */
public final class ModLoader {
    private static final Logger LOGGER = Logger.getLogger("ModLoader");

    private ModLoader() {
    }

    public static Logger getLogger() {
        return LOGGER;
    }

    /** Ticks the mod's {@code onTickInGame} once per game tick while a world is open ({@code useClock}). */
    /** The mod hears of the key in its {@code keyboardEvent}, at each press, or each tick held with {@code repeat}. */
    /** An animated texture, which the game's texture manager draws each tick into the sheet it binds. */
    /** A picture of the mod's own in a free place of the terrain or item sheet; its number ({@code SpriteOverrides}). */
    public static int addOverride(String sheet, String picture) {
        return lazuria.mods.bridge125.api.SpriteOverrides.add(sheet, picture);
    }

    public static void addAnimation(net.minecraft.client.render.texture.DynamicTexture animation) {
        getMinecraftInstance().textureManager.addDynamicTexture(animation);
    }

    public static void registerKey(BaseMod mod, net.minecraft.client.options.KeyBinding binding, boolean repeat) {
        Keys.register(mod, binding, repeat);
    }

    /** The sprite index of worn armor drawn from {@code /armor/<name>_1.png} and {@code _2.png}. */
    public static int addArmor(String name) {
        return lazuria.mods.bridge125.api.era.Armors.addVariant(name);
    }

    /** A field of a class by its index or name, as FML's reflection helper reads it ({@code PrivateFields}). */
    public static Object getPrivateValue(Class<?> type, Object instance, int index) {
        return lazuria.mods.bridge125.api.fml.common.PrivateFields.getPrivateValue(type, instance, index);
    }

    public static Object getPrivateValue(Class<?> type, Object instance, String name) {
        return lazuria.mods.bridge125.api.fml.common.PrivateFields.getPrivateValue(type, instance, name);
    }

    public static void setPrivateValue(Class<?> type, Object instance, int index, Object value) {
        lazuria.mods.bridge125.api.fml.common.PrivateFields.setPrivateValue(type, instance, index, value);
    }

    public static void setPrivateValue(Class<?> type, Object instance, String name, Object value) {
        lazuria.mods.bridge125.api.fml.common.PrivateFields.setPrivateValue(type, instance, name, value);
    }

    public static void setInGameHook(BaseMod mod, boolean enable, boolean useClock) {
        Callbacks.inGame(mod, enable, useClock);
    }

    public static void addSpawn(Class<?> type, int weight, int least, int most,
            net.minecraft.entity.mob.MobCategory group) {
        lazuria.mods.bridge125.api.era.Biomes.addSpawn(type, weight, least, most, group);
    }

    private static int entityIds = 3000;

    /** ModLoader 1.2.5's {@code getUniqueEntityId()}: the next of its own numbers, from 3000. */
    public static synchronized int getUniqueEntityId() {
        return entityIds++;
    }

    public static void setInGUIHook(BaseMod mod, boolean enable, boolean useClock) {
        Callbacks.inGui(mod, enable, useClock);
    }

    public static Minecraft getMinecraftInstance() {
        return (Minecraft) Access.minecraft_instance(null);
    }

    /** Shows a screen when the player is the client's own, as ModLoader 1.2.5 does. */
    public static void openGUI(PlayerEntity player, Screen screen) {
        Minecraft game = getMinecraftInstance();
        if (game.player == player && screen != null) {
            game.openScreen(screen);
        }
    }

    /** Stops the game with the mod's error, as ModLoader 1.2.5 under Forge does. */
    public static void throwException(String message, Throwable error) {
        LOGGER.log(java.util.logging.Level.SEVERE, message, error);
        throw new RuntimeException(message, error);
    }

    public static void throwException(Throwable error) {
        throwException("Exception in ModLoader", error);
    }

    /** A translation of the game's language (Beta has en_US only, so another language is never shown). */
    public static void addLocalization(String key, String value) {
        translations().setProperty(key, value);
    }

    public static void addLocalization(String key, String language, String value) {
        if (language.equals("en_US")) {
            addLocalization(key, value);
        }
    }

    /** A TileEntity class under its save id, through the registry facade. */
    public static void registerTileEntity(Class<? extends BlockEntity> type, String id) {
        Mods.registries.register(Registries.Kind.TILE_ENTITY, Mods.owner, id, -1, type);
    }

    /** {@link #registerTileEntity(Class, String)} drawn by the mod's renderer. */
    @SuppressWarnings("unchecked")
    public static void registerTileEntity(Class<? extends BlockEntity> type, String id, BlockEntityRenderer renderer) {
        registerTileEntity(type, id);
        BlockEntityRenderDispatcher dispatcher = BlockEntityRenderDispatcher.INSTANCE;
        ((java.util.Map<Class<?>, BlockEntityRenderer>) Access.block_entity_renderers(dispatcher)).put(type, renderer);
        renderer.init(dispatcher);
    }

    /** An entity class under its save name and network id, through the registry facade. */
    public static void registerEntityID(Class<? extends Entity> type, String name, int id) {
        Mods.registries.register(Registries.Kind.ENTITY, Mods.owner, name, id, type);
    }

    /** A new block render type the mod draws ({@code renderWorldBlock}, {@code renderInvBlock}). */
    public static int getUniqueBlockModelID(BaseMod mod, boolean item3d) {
        return lazuria.mods.bridge125.api.era.Models.take(mod, item3d);
    }

    public static boolean renderWorldBlock(net.minecraft.client.render.block.BlockRenderer renderer,
            net.minecraft.world.WorldView world, int x, int y, int z, Block block, int type) {
        return lazuria.mods.bridge125.api.era.Models.renderWorld(renderer, world, x, y, z, block, type);
    }

    public static void renderInvBlock(net.minecraft.client.render.block.BlockRenderer renderer, Block block,
            int metadata, int type) {
        lazuria.mods.bridge125.api.era.Models.renderInventory(renderer, block, metadata, type);
    }

    public static boolean renderBlockIsItemFull3D(int type) {
        return lazuria.mods.bridge125.api.era.Models.full3d(type);
    }

    /**
     * Always 0: Forge 1.2.5's ModLoader (FML's) answers no burn time here, whatever the mods' {@code addFuel} say,
     * so a mod asking it (BuildCraft's stirling engine) burns no mod's fuel, Railcraft's coke among them. The
     * furnace asks the mods through FML's fuel lookup ({@link Mods#fuel}).
     */
    public static int addAllFuel(int id, int damage) {
        return 0;
    }

    /** Tells each loaded mod of a stack taken from a crafting grid, as a mod's own crafting slot asks. */
    public static void takenFromCrafting(PlayerEntity player, ItemStack stack, net.minecraft.inventory.Inventory grid) {
        for (BaseMod mod : Mods.LOADED) {
            mod.takenFromCrafting(player, stack, grid);
        }
    }

    /**
     * A mod's custom payload channel. ModLoader 1.2.5 hands a channel's packets to the mod's
     * {@code receiveCustomPacket} on a multiplayer connection only: a guest's payloads from its Lazuria
     * host ({@link Channels}); single player gets none.
     */
    public static void registerPacketChannel(BaseMod mod, String channel) {
        CHANNELS.put(channel, mod);
    }

    private static final java.util.Map<String, BaseMod> CHANNELS = new java.util.HashMap<>();

    /** The mod that registered the channel, or null. */
    static BaseMod channel(String channel) {
        return CHANNELS.get(channel);
    }

    /**
     * Sends a packet to the server, as ModLoader 1.2.5 does on a multiplayer connection: a custom payload
     * goes to the Lazuria host this client joined ({@link Channels}), and so does a mod's own packet
     * ({@link ModPackets}); single player sends nothing.
     */
    public static void sendPacket(net.minecraft.network.packet.Packet packet) {
        if (Channels.isPayload(packet)) {
            Channels.send(packet);
        } else if (ModPackets.owns(packet)) {
            ModPackets.send(packet);
        } else if (getMinecraftInstance().getNetworkHandler() != null) {
            getMinecraftInstance().getNetworkHandler().sendPacket(packet);
        }
    }

    /** An image of the selected texture pack; a missing one stops the mod, as ModLoader 1.2.5 does. */
    public static java.awt.image.BufferedImage loadImage(net.minecraft.client.render.texture.TextureManager textures,
            String path) throws Exception {
        java.io.InputStream in = getMinecraftInstance().texturePacks.selected.getResource(path);
        if (in == null) {
            throw new Exception("Image not found: " + path);
        }
        try {
            java.awt.image.BufferedImage image = javax.imageio.ImageIO.read(in);
            if (image == null) {
                throw new Exception("Image corrupted: " + path);
            }
            return image;
        } finally {
            in.close();
        }
    }

    public static List<BaseMod> getLoadedMods() {
        return new ArrayList<>(Mods.LOADED);
    }

    /**
     * Whether a 1.2.5 mod of that name is constructed, as Forge 1.2.5 answers: a mod counts once its constructor
     * returned (a mod asking for itself there, as Railcraft does to find a second copy, is not yet counted), and
     * before its {@code load()} runs; by the mod class's simple name ({@code mod_Forestry}), or its full one (a moved
     * class's, which the translation spells {@code era125.mod_BuildCraftCore}).
     */
    public static boolean isModLoaded(String name) {
        for (Class<?> mod : Mods.CONSTRUCTED) {
            if (mod.getName().equals(name) || mod.getSimpleName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    public static void registerBlock(Block block) {
        registerBlock(block, null);
    }

    /** Gives the block its block item, of the mod's class when it names one, as ModLoader 1.2.5 does. */
    public static void registerBlock(Block block, Class<?> itemType) {
        int id = block.id;
        try {
            Item.BY_ID[id] = itemType == null ? new BlockItem(id - 256)
                    : (Item) itemType.getConstructor(int.class).newInstance(id - 256);
        } catch (ReflectiveOperationException error) {
            throw new IllegalArgumentException("1.2.5 bridge: block item " + itemType.getName(), error);
        }
    }

    /**
     * Names a block, an item or a stack in the game's language table: {@code <key>.name}; one without a key is
     * {@code item.null} or {@code tile.null}, as 1.2.5 answers for it (an item that draws its own name, Extra Bees').
     */
    public static void addName(Object instance, String name) {
        String key;
        if (instance instanceof Item) {
            key = ((Item) instance).getTranslationKey();
        } else if (instance instanceof Block) {
            key = ((Block) instance).getTranslationKey();
        } else if (instance instanceof ItemStack) {
            ItemStack stack = (ItemStack) instance;
            key = Item.BY_ID[stack.id].getTranslationKey(stack);
        } else {
            throw new IllegalArgumentException("1.2.5 bridge: cannot name " + instance);
        }
        if (key == null) { // 1.2.5's unnamed item or block answers "item.null" or "tile.null", which takes the name
            key = instance instanceof Block ? "tile.null" : "item.null";
        }
        translations().setProperty(key + ".name", name);
    }

    public static void addRecipe(ItemStack output, Object... recipe) {
        CraftingManager.getInstance().registerShaped(output, recipe);
    }

    public static void addShapelessRecipe(ItemStack output, Object... ingredients) {
        CraftingManager.getInstance().registerShapeless(output, ingredients);
    }

    public static void addSmelting(int input, ItemStack output) {
        SmeltingManager.getInstance().register(input, output);
    }

    /** The language table: the one {@link Properties} field of the game's language class. */
    public static Properties translations() {
        Language language = Language.getInstance();
        for (Field field : Language.class.getDeclaredFields()) {
            if (field.getType() == Properties.class) {
                field.setAccessible(true);
                try {
                    return (Properties) field.get(language);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException("1.2.5 bridge: language table", error);
                }
            }
        }
        throw new IllegalStateException("1.2.5 bridge: the language class has no table");
    }
}
