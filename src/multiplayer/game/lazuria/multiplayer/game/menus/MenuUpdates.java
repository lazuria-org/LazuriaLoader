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
            ItemStack before = (ItemStack) menu.items.get(i);
            // a stack with data of its own is always told of: its copy here may share the data, and only the guest's
            // record of what it was sent knows a change (WireStacks)
            if (!ItemStack.matches(before, now) || StackData.of(now) != null) {
                ItemStack told = now == null ? null : now.copy();
                remembered(menu).set(i, told);
                for (Object listener : menu.listeners) {
                    ((InventoryMenuListener) listener).onSlotChanged(menu, i, told);
                }
            }
        }
    }

    /** A slot of the guest's menu changed: it is told, unless its own click showed it already; the data alone is told then. */
    public static void slot(GuestPlayer p, InventoryMenu changed, int slot, ItemStack stack) {
        boolean dataAlone = p.sent.dataAlone(changed, slot, stack);
        int before = p.sent.item(changed, slot);
        if (!p.sent.changed(changed, slot, stack) || changed.getSlot(slot) instanceof
                net.minecraft.inventory.slot.CraftingResultSlot || GuestMenus.beyond(p.guest, changed, slot)) {
            return;
        }
        if (!p.quantityOnly) {
            p.inFlight.told(changed.networkId, slot, p.guest.host.ticks);
            StackData.send(p.guest, GuestMenus.slotPacket(changed.networkId, slot, stack));
        } else if (dataAlone) {
            StackData.alone(p.guest, changed.networkId, slot, stack);
        } else {
            p.inFlight.moved(slot);
            p.effects.changed(slot, before, stack == null ? 0 : stack.id);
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
     * once more, which stopped the host. What the cursor holds falls to the ground, as when the menu closes well: a
     * mod's own closing code may leave it (Forestry's tools), and single player's screen then closes the player's own
     * menu after it, which lets it fall. On a host it stayed on a cursor the guest saw empty.
     */
    public static void close(GuestPlayer player) {
        InventoryMenu menu = player.menu;
        try {
            menu.close(player);
        } catch (RuntimeException | LinkageError error) {
            if (FAILED.add(menu.getClass().getName() + " closing")) {
                player.guest.host.settings.diagnostics.log(Severity.WARNING, "the menu " + menu.getClass().getName()
                        + " failed as it closed; it is closed all the same: " + error);
            }
        } finally {
            player.menu = player.playerMenu;
            ItemStack cursor = player.inventory.getCursorItem();
            player.inventory.setCursorItem(null);
            if (cursor != null) {
                player.dropItem(cursor);
            }
        }
    }
}
