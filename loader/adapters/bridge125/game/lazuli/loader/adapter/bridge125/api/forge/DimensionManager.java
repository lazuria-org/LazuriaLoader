package lazuli.loader.adapter.bridge125.api.forge;

import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;

/**
 * Forge 1.2.5's table of dimensions and their worlds, as single player and a Lazuli host have them: one
 * world at a time, the client's. Beta's dimensions are the overworld (0) and the nether (-1); a mod's
 * {@link #registerDimension} adds its number. A dimension's world is the client's world while the client
 * is in it, else none, and its provider is that world's, else a new one of the number without a world.
 */
public class DimensionManager {
    private static final Map<Integer, Dimension> REGISTERED = new TreeMap<>();
    private static final Map<Integer, Boolean> SPAWN = new TreeMap<>();

    public static synchronized boolean registerDimension(int id, Dimension provider, boolean loadSpawn) {
        if (id == 0 || id == -1 || REGISTERED.containsKey(id)) {
            return false;
        }
        REGISTERED.put(id, provider);
        SPAWN.put(id, loadSpawn);
        return true;
    }

    public static synchronized Integer[] getIDs() {
        TreeMap<Integer, Boolean> ids = new TreeMap<>();
        ids.put(-1, true);
        ids.put(0, true);
        for (Integer id : REGISTERED.keySet()) {
            ids.put(id, true);
        }
        return ids.keySet().toArray(new Integer[0]);
    }

    public static synchronized Dimension getProvider(int id) {
        World world = getWorld(id);
        if (world != null) {
            return world.dimension;
        }
        return REGISTERED.containsKey(id) ? REGISTERED.get(id) : Dimension.fromId(id);
    }

    public static World getWorld(int id) {
        Minecraft game = ModLoader.getMinecraftInstance();
        World world = game == null ? null : game.world;
        return world != null && world.dimension.id == id ? world : null;
    }

    public static World[] getWorlds() {
        Minecraft game = ModLoader.getMinecraftInstance();
        return game == null || game.world == null ? new World[0] : new World[] {game.world};
    }

    public static synchronized boolean shouldLoadSpawn(int id) {
        return id == 0 || Boolean.TRUE.equals(SPAWN.get(id));
    }
}
