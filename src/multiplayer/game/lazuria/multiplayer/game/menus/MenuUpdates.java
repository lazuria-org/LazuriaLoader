package lazuria.multiplayer.game.menus;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.api.Severity;
import lazuria.multiplayer.game.guest.GuestPlayer;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.menu.InventoryMenuListener;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * What of a guest's menu may fail alone: its closing (rule {@code menus.close-isolated}), and the look of it for what
 * changed in it, which single player never takes at a mod's machine (rule {@code menus.update-isolated}). A 1.2.5
 * mod's own part of that look may never have run: ThaumCraft's arcane furnace, crystallizer, duplicator and infusers go
 * through their slots there as if they were the players looking on, and the error put every guest that opened one out
 * of the world. Such a part fails alone, logged once: the game's own part before it has told the guest of the slots, and
 * the machine's numbers reach it with its block entity. Others (that mod's condenser and bore) leave the game's part
 * out, and a slot emptied in the tick it was filled went on showing its stack: the game's part follows each mod's, and
 * finds nothing left to tell when the mod ran it.
 */
public final class MenuUpdates {
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private MenuUpdates() {
    }

    @SuppressWarnings("unchecked")
    private static java.util.List<Object> remembered(InventoryMenu menu) {
        return (java.util.List<Object>) menu.items;
    }

    private static void slots(InventoryMenu menu) {
        for (int i = 0; i < menu.slots.size() && i < menu.items.size(); i++) {
            ItemStack now = ((InventorySlot) menu.slots.get(i)).getItem();
            if (!ItemStack.matches((ItemStack) menu.items.get(i), now)) {
                ItemStack told = now == null ? null : now.copy();
                remembered(menu).set(i, told);
                for (Object listener : menu.listeners) {
                    ((InventoryMenuListener) listener).onSlotChanged(menu, i, told);
                }
            }
        }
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
        if (!menu.getClass().getName().startsWith("net.minecraft.")) {
            slots(menu);
        }
    }

    /**
     * Closes the guest's menu, whatever its mod's closing code does. Forestry's letter asks for the letter in the
     * inventory: a guest that died with one open was put out of the world by the error, and as it left the menu closed
     * once more, which stopped the host. What the cursor holds falls to the ground, as when the menu closes well.
     */
    public static void close(GuestPlayer player) {
        InventoryMenu menu = player.menu;
        try {
            menu.close(player);
        } catch (RuntimeException | LinkageError error) {
            ItemStack cursor = player.inventory.getCursorItem();
            player.inventory.setCursorItem(null);
            if (cursor != null) {
                player.dropItem(cursor);
            }
            if (FAILED.add(menu.getClass().getName() + " closing")) {
                player.guest.host.settings.diagnostics.log(Severity.WARNING, "the menu " + menu.getClass().getName()
                        + " failed as it closed; it is closed all the same: " + error);
            }
        } finally {
            player.menu = player.playerMenu;
        }
    }
}
