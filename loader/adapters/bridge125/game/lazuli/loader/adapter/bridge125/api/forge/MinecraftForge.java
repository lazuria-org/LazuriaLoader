package lazuli.loader.adapter.bridge125.api.forge;

import java.util.Hashtable;
import java.util.LinkedList;
import java.util.List;
import lazuli.loader.adapter.bridge125.api.BaseMod;
import lazuli.loader.adapter.bridge125.api.forge.oredict.OreDictionary;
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
}
