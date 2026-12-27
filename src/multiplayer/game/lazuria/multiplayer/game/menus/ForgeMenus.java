package lazuria.multiplayer.game.menus;

import java.lang.reflect.Method;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;

/**
 * A Forge 1.2.5 menu (a mod's {@code EntityPlayer.openGui(mod, id, world, x, y, z)}) carried from the host to the
 * guest's client as 1.2.5's server carries it: the mod, the menu id and the place, with which the client's own
 * handler builds the screen (rule {@code menus.forge-open}). A replay of the guest's click cannot stand in for it: a
 * mod may check what only the server knows before it opens (Railcraft's coke oven asks for its multiblock's master).
 * The 1.2.5 bridge's {@code Guis} keeps the last open per player; without the bridge there is none.
 */
public final class ForgeMenus {
    private static final String GUIS = "lazuria.mods.bridge125.api.era.Guis";
    private static Method opened;
    private static Method openNamed;
    private static boolean absent;

    private ForgeMenus() {
    }

    /** Host: the Forge menu the 1.2.5 bridge last opened for this player, taken once, or null. */
    static Object[] forgeMenuOf(Object player) {
        return (Object[]) call(true, player);
    }

    /**
     * Guest: when the host named a Forge menu and the client's open menu is not the host's class, opens the named
     * mod's screen for {id, x, y, z}, as 1.2.5's client opens the server's.
     */
    public static void openForgeMenu(Object openMenu, String menuClass, String modClass, int[] forge) {
        if (!modClass.isEmpty() && !openMenu.getClass().getName().equals(menuClass)) {
            call(false, modClass, forge[0], forge[1], forge[2], forge[3]);
        }
    }

    private static synchronized Object call(boolean host, Object... args) {
        if (absent) {
            return null;
        }
        try {
            if (opened == null) {
                Class<?> guis = Class.forName(GUIS, true, ForgeMenus.class.getClassLoader());
                opened = guis.getMethod("opened", Object.class);
                openNamed = guis.getMethod("openNamed", String.class, int.class, int.class, int.class, int.class);
            }
            return host ? opened.invoke(null, args) : openNamed.invoke(null, args);
        } catch (ClassNotFoundException none) {
            absent = true; // no 1.2.5 mods: no Forge menus
            return null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Forge menu: " + error, error);
        }
    }
}
