package lazuria.multiplayer.game.joined;

import lazuria.multiplayer.modcode.LeftMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.inventory.menu.InventoryMenu;

/**
 * Guest: a mod's own code that closes its window here leaves the menu open (rule {@code guest.menu-left}), for in a network
 * world the game waits for the server's word on that. Forestry does so as a player takes up the open bag itself, and no
 * other bag of the kind showed a window afterwards. The client closes the menu, and with that tells the host.
 */
final class LeftMenus {
    private static final LeftMenu LOOK = new LeftMenu();

    private LeftMenus() {
    }

    static void tick(Minecraft mc) {
        InventoryMenu menu = mc.player.menu;
        boolean ofMod = menu != mc.player.playerMenu && ShownEntity.ofMod(menu.getClass());
        if (LOOK.left(ofMod ? menu : null, mc.screen != null)) {
            mc.player.closeMenu();
        }
    }
}
