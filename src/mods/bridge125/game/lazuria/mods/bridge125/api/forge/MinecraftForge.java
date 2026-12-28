package lazuria.mods.bridge125.api.forge;

import java.util.Hashtable;
import java.util.LinkedList;
import java.util.List;
import lazuria.mods.bridge125.api.BaseMod;
import lazuria.mods.bridge125.api.era.Harvest;
import lazuria.mods.bridge125.api.forge.oredict.OreDictionary;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The part of Forge 1.2.5's {@code MinecraftForge} the bridge carries out on Beta 1.7.3. It stands
 * for Forge 3.3.8.152, the release the corpus's mods were built against. A member missing here
 * refuses the mod that calls it before the game starts.
 */
public class MinecraftForge {
    private static final int MAJOR = 3;
    private static final int MINOR = 3;
    private static final int REVISION = 8;
    private static final int BUILD = 152;
    private static final Hashtable<BaseMod, IGuiHandler> GUI_HANDLERS = new Hashtable<>();
    /** Kept as Forge keeps them; single player makes no connection, so none is told of one. */
    private static final LinkedList<IConnectionHandler> CONNECTION_HANDLERS = new LinkedList<>();
    private static final List<IBucketHandler> BUCKET_HANDLERS = new java.util.ArrayList<>();
    private static final List<IDestroyToolHandler> DESTROY_TOOL_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static final List<AchievementPage> ACHIEVEMENT_PAGES = new java.util.ArrayList<>();
    private static final List<ISaveEventHandler> SAVE_HANDLERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static String getVersionString() {
        return String.format("Minecraft Forge %d.%d.%d.%d", MAJOR, MINOR, REVISION, BUILD);
    }

    /** Stops the game when the mod needs another major version or a later one; warns on another minor. */
    public static void versionDetect(String mod, int major, int minor, int revision) {
        if (major != MAJOR) {
            killMinecraft(mod, "MinecraftForge Major Version Mismatch, expecting " + major + ".x.x");
        } else if (minor > MINOR || minor == MINOR && revision > REVISION) {
            killMinecraft(mod, "MinecraftForge Too Old, need at least " + major + "." + minor + "." + revision);
        } else if (minor != MINOR) {
            System.out.println(mod + ": MinecraftForge minor version mismatch, expecting " + major + "." + minor
                    + ".x, may lead to unexpected behavior");
        }
    }

    public static void killMinecraft(String mod, String message) {
        throw new RuntimeException(mod + ": " + message);
    }

    /** The bridge runs on the client only. */
    public static boolean isClient() {
        return true;
    }

    public static void registerOreHandler(IOreHandler handler) {
        OreDictionary.registerOreHandler(handler);
    }

    public static void registerOre(String name, ItemStack ore) {
        OreDictionary.registerOre(name, ore);
    }

    public static List<ItemStack> getOreClass(String name) {
        return OreDictionary.getOres(name);
    }

    public static void setGuiHandler(BaseMod mod, IGuiHandler handler) {
        GUI_HANDLERS.put(mod, handler);
    }

    public static IGuiHandler getGuiHandler(BaseMod mod) {
        return GUI_HANDLERS.get(mod);
    }

    public static void registerConnectionHandler(IConnectionHandler handler) {
        CONNECTION_HANDLERS.add(handler);
    }

    /** The bridge's: the connection handlers in registration order, told of a Lazuria host's connections. */
    public static List<IConnectionHandler> connectionHandlers() {
        return new java.util.ArrayList<>(CONNECTION_HANDLERS);
    }

    /** An item's tool class and harvest level ({@code "pickaxe"}, {@code "shovel"}, {@code "axe"}, or a mod's). */
    public static void setToolClass(Item item, String toolClass, int level) {
        Harvest.setToolClass(item, toolClass, level);
    }

    /** The level of a tool class the block needs at a metadata value, and that class mines it fast. */
    public static void setBlockHarvestLevel(Block block, int metadata, String toolClass, int level) {
        Harvest.setLevel(block, metadata, toolClass, level);
    }

    /** {@link #setBlockHarvestLevel(Block, int, String, int)} for each of the 16 metadata values. */
    public static void setBlockHarvestLevel(Block block, String toolClass, int level) {
        for (int metadata = 0; metadata < 16; metadata++) {
            setBlockHarvestLevel(block, metadata, toolClass, level);
        }
    }

    public static void removeBlockEffectiveness(Block block, int metadata, String toolClass) {
        Harvest.removeEffectiveness(block, metadata, toolClass);
    }

    public static void removeBlockEffectiveness(Block block, String toolClass) {
        for (int metadata = 0; metadata < 16; metadata++) {
            removeBlockEffectiveness(block, metadata, toolClass);
        }
    }

    /** Asked when an empty bucket is used on a block, in registration order ({@link #fillCustomBucket}). */
    public static void registerCustomBucketHandler(IBucketHandler handler) {
        BUCKET_HANDLERS.add(handler);
    }

    /** The first handler's full bucket for the block, or {@code null} when none takes its liquid. */
    public static ItemStack fillCustomBucket(net.minecraft.world.World world, int x, int y, int z) {
        for (IBucketHandler handler : BUCKET_HANDLERS) {
            ItemStack filled = handler.fillCustomBucket(world, x, y, z);
            if (filled != null) {
                return filled;
            }
        }
        return null;
    }

    /** Keeps the page; Beta's achievements screen shows its one page only ({@link AchievementPage}). */
    public static void registerAchievementPage(AchievementPage page) {
        for (AchievementPage known : ACHIEVEMENT_PAGES) {
            if (known.getName().equals(page.getName())) {
                throw new RuntimeException("Duplicate achievement page name \"" + page.getName() + "\"!");
            }
        }
        ACHIEVEMENT_PAGES.add(page);
    }

    public static AchievementPage getAchievementPage(int index) {
        return ACHIEVEMENT_PAGES.get(index);
    }

    public static AchievementPage getAchievementPage(String name) {
        for (AchievementPage page : ACHIEVEMENT_PAGES) {
            if (page.getName().equals(name)) {
                return page;
            }
        }
        return null;
    }

    public static java.util.Set<AchievementPage> getAchievementPages() {
        return new java.util.LinkedHashSet<>(ACHIEVEMENT_PAGES);
    }

    public static boolean isAchievementInPages(net.minecraft.stat.achievement.AchievementStat achievement) {
        for (AchievementPage page : ACHIEVEMENT_PAGES) {
            if (page.getAchievements().contains(achievement)) {
                return true;
            }
        }
        return false;
    }

    /** Told when a used up tool leaves the player's hand, in registration order. */
    /** Asked, in registration order, before a player picks an item up ({@link ForgeHooks#onItemPickup}). */
    public static void registerPickupHandler(IPickupHandler handler) {
        ForgeHooks.PICKUP_HANDLERS.add(handler);
    }

    public static void registerDestroyToolHandler(IDestroyToolHandler handler) {
        DESTROY_TOOL_HANDLERS.add(handler);
    }

    /** The destroy tool handlers, told when a used up tool leaves the hand ({@code ForgeEvents}). */
    public static List<IDestroyToolHandler> destroyToolHandlers() {
        return DESTROY_TOOL_HANDLERS;
    }

    /** Told of world and chunk loads and saves ({@code api/era/ForgeEvents}), in registration order. */
    public static void registerSaveHandler(ISaveEventHandler handler) {
        SAVE_HANDLERS.add(handler);
    }

    /** The save handlers, for the bridge's game sites. */
    public static List<ISaveEventHandler> saveHandlers() {
        return java.util.Collections.unmodifiableList(SAVE_HANDLERS);
    }

    /** Asked when bonemeal is used on a block, before Beta's own use ({@code api/era/Grass}). */
    public static void registerBonemealHandler(IBonemealHandler handler) {
        lazuria.mods.bridge125.api.era.Grass.registerBonemealHandler(handler);
    }

    /** A plant bonemeal grows on grass besides tall grass, weighted against Beta's dandelion (20) and rose (10). */
    public static void addGrassPlant(int id, int metadata, int probability) {
        lazuria.mods.bridge125.api.era.Grass.addPlant(id, metadata, probability);
    }

    /** A seed tall grass drops, weighted against Beta's seeds (10). */
    public static void addGrassSeed(int id, int metadata, int quantity, int probability) {
        lazuria.mods.bridge125.api.era.Grass.addSeed(id, metadata, quantity, probability);
    }

    /** Forge's dungeon loot ({@code api/era/DungeonLoot}). */
    public static void addDungeonLoot(ItemStack item, float rarity) {
        addDungeonLoot(item, rarity, 1, 1);
    }

    public static synchronized float addDungeonLoot(ItemStack item, float rarity, int least, int most) {
        lazuria.mods.bridge125.api.era.DungeonLoot.add(item, rarity, least, most);
        return rarity;
    }

    public static ItemStack getRandomDungeonLoot(java.util.Random random) {
        return lazuria.mods.bridge125.api.era.DungeonLoot.random(random);
    }

    /** Asked how long the furnace burns a stack, before the mods' {@code addFuel} ({@link IFuelHandler}). */
    public static void registerFuelHandler(IFuelHandler handler) {
        ForgeHooks.FUEL_HANDLERS.add(handler);
    }

    /** Forge's chunk load handlers, which a dedicated host asks ({@link IChunkLoadHandler}). */
    public static synchronized void registerChunkLoadHandler(IChunkLoadHandler handler) {
        CHUNK_HANDLERS.add(handler);
    }

    private static final List<IChunkLoadHandler> CHUNK_HANDLERS = new java.util.ArrayList<>();

    /** Whether a mod keeps the chunk loaded, as Forge asks before it unloads one: a handler that fails keeps none. */
    public static synchronized boolean keepsChunk(net.minecraft.world.chunk.WorldChunk chunk) {
        for (IChunkLoadHandler handler : CHUNK_HANDLERS) {
            try {
                if (!handler.canUnloadChunk(chunk)) {
                    return true;
                }
            } catch (RuntimeException | LinkageError error) {
                failed(handler, error);
            }
        }
        return false;
    }

    /** The chunks a world ticks at random, to which a mod adds those it keeps, as Forge lets it each tick. */
    public static synchronized void activeChunks(net.minecraft.world.World world, java.util.Set<?> chunks) {
        for (IChunkLoadHandler handler : CHUNK_HANDLERS) {
            try {
                handler.addActiveChunks(world, chunks);
            } catch (RuntimeException | LinkageError error) {
                failed(handler, error);
            }
        }
    }

    private static final java.util.Set<String> FAILED = new java.util.HashSet<>();

    private static void failed(IChunkLoadHandler handler, Throwable error) {
        if (FAILED.add(handler.getClass().getName())) {
            lazuria.mods.bridge125.api.ModLoader.getLogger().warning("the chunk load handler " + handler.getClass().getName()
                    + " failed (told once): " + error);
        }
    }

    /** Asked when a mod's hoe calls {@link ForgeHooks#onUseHoe}. */
    public static void registerHoeHandler(IHoeHandler handler) {
        ForgeHooks.HOE_HANDLERS.add(handler);
    }

    /** Asked when a mod's bow shoots ({@link ForgeHooks#onArrowLoose}). */
    public static void registerArrowLooseHandler(IArrowLooseHandler handler) {
        ForgeHooks.ARROW_LOOSE_HANDLERS.add(handler);
    }

    /** Asked before a player attacks or right-clicks an entity ({@link ForgeHooks#onEntityInteract}). */
    public static void registerEntityInteractHandler(IEntityInteractHandler handler) {
        ForgeHooks.INTERACT_HANDLERS.add(handler);
    }

    /**
     * Forge's network entity: a mod entity Forge spawns on clients with its own spawn packet. A Lazuria
     * host spawns entities on guests as Beta's server does, so the bridge keeps nothing and answers true;
     * the entity's name and number come from {@code ModLoader.registerEntityID}, as with Forge.
     */
    public static boolean registerEntity(Class<?> entity, NetworkMod mod, int id, int trackingRange,
            int updateFrequency, boolean sendVelocity) {
        return true;
    }

    /** Told of each stack taken from a crafting grid ({@link ForgeHooks#onTakenFromCrafting}). */
    public static void registerCraftingHandler(ICraftingHandler handler) {
        ForgeHooks.CRAFTING_HANDLERS.add(handler);
    }

    /** Forge's minecart registry ({@code api/era/CartItems}): the item that places a cart class and kind. */
    public static void registerMinecart(Class<?> cart, ItemStack item) {
        registerMinecart(cart, 0, item);
    }

    public static void registerMinecart(Class<?> cart, int kind, ItemStack item) {
        lazuria.mods.bridge125.api.era.CartItems.register(cart, kind, item);
    }

    public static void removeMinecart(Class<?> cart, int kind) {
        lazuria.mods.bridge125.api.era.CartItems.remove(cart, kind);
    }

    public static ItemStack getItemForCart(Class<?> cart) {
        return getItemForCart(cart, 0);
    }

    public static ItemStack getItemForCart(Class<?> cart, int kind) {
        return lazuria.mods.bridge125.api.era.CartItems.itemFor(cart, kind);
    }

    public static ItemStack getItemForCart(net.minecraft.entity.vehicle.MinecartEntity cart) {
        return getItemForCart(cart.getClass(), cart.type);
    }

    public static Class<?> getCartClassForItem(ItemStack item) {
        return lazuria.mods.bridge125.api.era.CartItems.classFor(item);
    }

    public static int getCartTypeForItem(ItemStack item) {
        return lazuria.mods.bridge125.api.era.CartItems.kindFor(item);
    }

    public static java.util.Set<ItemStack> getAllCartItems() {
        return lazuria.mods.bridge125.api.era.CartItems.all();
    }

    /** Told of each cart's tick and collisions, and asked before a click on a cart ({@code api/era/CartEvents}). */
    public static void registerMinecartHandler(IMinecartHandler handler) {
        lazuria.mods.bridge125.api.era.CartEvents.register(handler);
    }

    /** Forge's tries at dungeon loot: kept, as the loot is ({@link #addDungeonLoot}). */
    public static void setDungeonLootTries(int tries) {
        dungeonLootTries = tries;
    }

    public static int getDungeonLootTries() {
        return dungeonLootTries;
    }

    private static int dungeonLootTries = 8;
}
