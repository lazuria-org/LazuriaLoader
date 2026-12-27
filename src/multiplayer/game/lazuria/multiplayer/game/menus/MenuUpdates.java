package lazuria.multiplayer.game.menus;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.api.Severity;
import lazuria.multiplayer.game.guest.GuestPlayer;
import net.minecraft.inventory.menu.InventoryMenu;

/**
 * The look of a guest's menu for what changed in it, which single player never takes at a mod's machine (rule
 * {@code menus.update-isolated}). A 1.2.5 mod's own part of it may never have run: ThaumCraft's arcane furnace,
 * crystallizer, duplicator and infusers go through their slots there as if they were the players looking on, and
 * the error put every guest that opened one out of the world. Such a part fails alone, logged once: the game's own
 * part before it has told the guest of the slots, and the machine's numbers reach it with its block entity.
 */
public final class MenuUpdates {
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private MenuUpdates() {
    }

    public static void tell(GuestPlayer player, InventoryMenu menu) {
        try {
            menu.updateListeners();
        } catch (RuntimeException | LinkageError error) {
            String type = menu.getClass().getName();
            if (type.startsWith("net.minecraft.")) {
                throw error;
            }
            if (FAILED.add(type)) {
                player.guest.host.settings.diagnostics.log(Severity.WARNING, "the menu " + type
                        + " failed to tell its guest what changed; its slots still show: " + error);
            }
        }
    }
}
