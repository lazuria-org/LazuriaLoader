package lazuli.loader.adapter.modloader.server;

import java.io.File;
import java.util.List;
import lazuli.loader.spi.AdapterContext;

/**
 * What the adapter asks of ModLoader's default-package side, which this package cannot name.
 * Implemented by {@code LazuliModLoaderHooks}.
 */
public interface SiteHandler {
    /** Before the init site: the adapter's context, the game directory and the mod classes in load order. */
    void prepare(AdapterContext context, File gameDir, List<String> modClasses);

    /** {@code mod.pre-init}: ModLoader's Init (the server instance, its configuration). */
    void begin(Object server);

    /** {@code mod.init}: loads every mod class in order (settings, then the constructor). */
    void load();

    /** {@code mod.post-init}: each mod's ModsLoaded, mining and use statistics, the saved configuration. */
    void finish();

    void tick(Object server);

    void populate(Object world, Object generator, int chunkX, int chunkZ);

    void login(Object player);

    void tracked(Object tracker, Object entity);

    /** The spawn packet for a registered mod entity, or {@code null}. */
    Object spawnPacket(Object entity);

    /** The furnace's fuel time for a stack: the mods' answer when the game's is 0 and the stack is set. */
    int fuel(Object stack, int value);

    void smelted(Object player, Object stack);

    /** An unknown console command: whether a mod's HandleCommand took it. */
    boolean command(Object handler, Object pending);

    /** {@code /time}: sets the world time without shifting scheduled ticks, as ModLoaderMP's handler does. */
    void setTime(Object world, long time);

    void crafted(Object player, Object stack);
}
