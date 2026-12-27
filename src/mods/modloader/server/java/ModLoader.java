import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;
import lazuli.loader.adapter.modloader.server.Content;
import lazuli.loader.adapter.modloader.server.Props;
import lazuli.loader.adapter.modloader.server.PrivateFields;
import lazuli.loader.adapter.modloader.server.Spawns;
import lazuli.loader.spi.AdapterContext;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.MobCategory;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.stat.achievement.AchievementStat;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkSource;
import net.minecraft.world.gen.chunk.NetherChunkGenerator;
import net.minecraft.world.gen.chunk.OverworldChunkGenerator;

/** ModLoader's server API (Beta 1.7.3), reimplemented from its behaviour by the lazuli-loader. */
public final class ModLoader {
    public static Level cfgLoggingLevel = Level.FINER;
    public static final boolean DEBUG = false;
    public static final Properties props = new Properties();
    public static final String VERSION = "ModLoader Server Beta 1.6.6v4 (lazuli-loader)";
    private static final Logger LOGGER = Logger.getLogger("ModLoader");
    static final List<BaseMod> MODS = new ArrayList<>();
    /** Iterated by OnTick; insertion order keeps two hooked mods in a fixed order. */
    static final LinkedHashMap<BaseMod, Boolean> HOOKS = new LinkedHashMap<>();
    static AdapterContext context;
    static File gameDir;
    static String loading = "?";
    private static MinecraftServer instance;
    private static long clock;
    private static int nextBlockModelId = 1000;
    private static int nextEntityId = 3000;
    private static int nextSprite = 255;

    private ModLoader() {
    }

    public static void Init(MinecraftServer server) {
        instance = server;
    }

    /** Loads one mod class by its entry name; private, as in ModLoader, where mods reach it by reflection. */
    private static void addMod(ClassLoader loader, String entry) {
        LazuliModLoaderHooks.addMod(loader, entry);
    }


    public static void AddAchievementDesc(AchievementStat achievement, String name, String description) {
        Content.describe(achievement, name, description);
    }

    public static int AddAllFuel(int itemId) {
        int ticks = 0;
        for (int i = 0; i < MODS.size() && ticks == 0; i++) {
            ticks = MODS.get(i).AddFuel(itemId);
        }
        return ticks;
    }

    public static int AddArmor(String armor) {
        return -1;
    }

    /** Server sprite indices count down from 255: a server never draws them, only their uniqueness counts. */
    public static int addOverride(String texture, String path) {
        int index = getUniqueSpriteIndex(texture);
        addOverride(texture, path, index);
        return index;
    }

    public static void addOverride(String texture, String path, int index) {
        LOGGER.finer("addOverride(" + texture + "," + path + "," + index + ")");
    }

    public static void AddRecipe(ItemStack result, Object[] pattern) {
        Content.shaped(result, pattern);
    }

    public static void AddShapelessRecipe(ItemStack result, Object[] ingredients) {
        Content.shapeless(result, ingredients);
    }

    public static void AddSmelting(int input, ItemStack result) {
        Content.smelting(input, result);
    }

    public static void AddSpawn(Class<?> type, int weight, MobCategory category) {
        Spawns.add(type, weight, category, null);
    }

    public static void AddSpawn(Class<?> type, int weight, MobCategory category, Biome[] biomes) {
        Spawns.add(type, weight, category, biomes);
    }

    public static void AddSpawn(String name, int weight, MobCategory category) {
        Spawns.add(name, weight, category, null);
    }

    public static void AddSpawn(String name, int weight, MobCategory category, Biome[] biomes) {
        Spawns.add(name, weight, category, biomes);
    }

    public static void RemoveSpawn(Class<?> type, MobCategory category) {
        Spawns.remove(type, category, null);
    }

    public static void RemoveSpawn(Class<?> type, MobCategory category, Biome[] biomes) {
        Spawns.remove(type, category, biomes);
    }

    public static void RemoveSpawn(String name, MobCategory category) {
        Spawns.remove(name, category, null);
    }

    public static void RemoveSpawn(String name, MobCategory category, Biome[] biomes) {
        Spawns.remove(name, category, biomes);
    }

    public static boolean DispenseEntity(World world, double x, double y, double z, int dx, int dz, ItemStack stack) {
        boolean handled = false;
        for (int i = 0; i < MODS.size() && !handled; i++) {
            handled = MODS.get(i).DispenseEntity(world, x, y, z, dx, dz, stack);
        }
        return handled;
    }

    public static List<BaseMod> getLoadedMods() {
        return Collections.unmodifiableList(MODS);
    }

    public static Logger getLogger() {
        return LOGGER;
    }

    public static MinecraftServer getMinecraftServerInstance() {
        return instance;
    }

    public static Object getPrivateValue(Class<?> owner, Object target, int index) {
        return PrivateFields.get(PrivateFields.byIndex(owner, index), target);
    }

    public static Object getPrivateValue(Class<?> owner, Object target, String name) throws NoSuchFieldException {
        return PrivateFields.get(PrivateFields.byName(context.mappings(), owner, name), target);
    }

    public static void setPrivateValue(Class<?> owner, Object target, int index, Object value) {
        PrivateFields.set(PrivateFields.byIndex(owner, index), target, value);
    }

    public static void setPrivateValue(Class<?> owner, Object target, String name, Object value)
            throws NoSuchFieldException {
        Field field = PrivateFields.byName(context.mappings(), owner, name);
        PrivateFields.set(field, target, value);
    }

    public static int getUniqueBlockModelID(BaseMod mod, boolean inventory) {
        return nextBlockModelId++;
    }

    public static int getUniqueEntityId() {
        return nextEntityId++;
    }

    public static int getUniqueSpriteIndex(String texture) {
        if (!texture.equals("/gui/items.png") && !texture.equals("/terrain.png")) {
            throw new RuntimeException("No registry for this texture: " + texture);
        }
        return nextSprite--;
    }

    public static boolean isModLoaded(String name) {
        try {
            Class<?> type = Class.forName(name, false, MinecraftServer.class.getClassLoader());
            for (BaseMod mod : MODS) {
                if (type.isInstance(mod)) {
                    return true;
                }
            }
            return false;
        } catch (ClassNotFoundException missing) {
            return false;
        }
    }

    public static void loadConfig() throws IOException {
        Props.loadLoaderConfig(gameDir, props);
    }

    public static void saveConfig() throws IOException {
        Props.saveLoaderConfig(gameDir, props);
    }

    /** Calls each in-game hook once per pass; a clocked hook only when the world time moved. */
    public static void OnTick(MinecraftServer server) {
        long time = 0L;
        if (server.worlds != null && server.worlds[0] != null) {
            time = server.worlds[0].getTime();
            for (BaseMod mod : new ArrayList<>(HOOKS.keySet())) {
                Boolean clocked = HOOKS.get(mod);
                if (clocked != null && (clock != time || !clocked)) {
                    mod.OnTickInGame(server);
                }
            }
        }
        clock = time;
    }

    public static void PopulateChunk(ChunkSource generator, int blockX, int blockZ, World world) {
        for (BaseMod mod : new ArrayList<>(MODS)) {
            if (generator instanceof OverworldChunkGenerator) {
                mod.GenerateSurface(world, world.random, blockX, blockZ);
            } else if (generator instanceof NetherChunkGenerator) {
                mod.GenerateNether(world, world.random, blockX, blockZ);
            }
        }
    }

    public static void RegisterBlock(Block block) {
        RegisterBlock(block, null);
    }

    public static void RegisterBlock(Block block, Class<?> itemClass) {
        Content.block(owner(), block, itemClass);
    }

    public static void RegisterEntityID(Class<?> type, String name, int id) {
        Content.entity(owner(), type, name, id);
    }

    public static void RegisterTileEntity(Class<?> type, String name) {
        Content.tileEntity(owner(), type, name);
    }

    public static void SetInGameHook(BaseMod mod, boolean enabled, boolean clocked) {
        if (enabled) {
            HOOKS.put(mod, clocked);
        } else {
            HOOKS.remove(mod);
        }
    }

    public static void TakenFromCrafting(PlayerEntity player, ItemStack stack) {
        for (BaseMod mod : new ArrayList<>(MODS)) {
            mod.TakenFromCrafting(player, stack);
        }
    }

    public static void TakenFromFurnace(PlayerEntity player, ItemStack stack) {
        for (BaseMod mod : new ArrayList<>(MODS)) {
            mod.TakenFromFurnace(player, stack);
        }
    }

    public static void OnItemPickup(PlayerEntity player, ItemStack stack) {
        for (BaseMod mod : new ArrayList<>(MODS)) {
            mod.OnItemPickup(player, stack);
        }
    }

    public static void ThrowException(String message, Throwable cause) {
        LOGGER.log(Level.SEVERE, "Unexpected exception", cause);
        throw new RuntimeException(message, cause);
    }

    public static void OpenGUI(PlayerEntity player, int type, Inventory inventory, InventoryMenu menu) {
        Content.openMenu(context.mappings(), player, type, inventory, menu);
    }

    private static String owner() {
        return "modloader:" + loading;
    }
}
