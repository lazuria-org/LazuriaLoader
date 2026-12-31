package lazuria.multiplayer.game.menus;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.ClickRange;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.CraftingResultSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.CloseInventoryMenuPacket;
import net.minecraft.network.packet.InventoryMenuClickSlotPacket;
import net.minecraft.network.packet.InventoryMenuConfirmPacket;
import net.minecraft.network.packet.InventoryMenuContentPacket;
import net.minecraft.network.packet.InventoryMenuSlotContentPacket;
import net.minecraft.network.packet.OpenInventoryMenuPacket;

/**
 * Menus run on the host; the guest's client shows a copy and sends clicks. A click runs the game's
 * own menu code for the guest; when the result differs from what the guest predicted, the click is
 * refused and the guest gets the whole content again, as the original server does. A guest whose
 * client says it has another menu open than the host's (a mod's menu that opened on one side only)
 * gets its clicks refused instead of applied to the wrong slots.
 */
public final class GuestMenus {
    private GuestMenus() {
    }

    /** A claim can change while the window is open. Revoke on both sides, even if no click follows. */
    public static boolean revokeIfDenied(Guest g) {
        int[] at = g.menuBlock;
        GuestPlayer p = g.player;
        if (at == null || p.menu == p.playerMenu || g.host.plugins == null || !g.host.plugins.active()
                || !lazuria.multiplayer.game.plugins.WorldEdits.containerBlocked(g, at[1], at[2], at[3])) return false;
        int window = p.menu.networkId;
        close(g);
        g.send(new CloseInventoryMenuPacket(window));
        p.sendContent(p.playerMenu);
        return true;
    }

    public static void click(Guest g, InventoryMenuClickSlotPacket packet) {
        GuestPlayer p = g.player;
        if (revokeIfDenied(g)) return;
        if (MenuBlock.machineGone(p)) {
            return; // the menu closes as the player ticks; no click may take from it before
        }
        InventoryMenu menu = p.menu;
        int window = packet.menuId; // replies name the window as the guest knows it
        if (!pending(g, window, menu) && window != menu.networkId || g.refused.containsKey(menu)) {
            return;
        }
        if (!g.declaredMenu.isEmpty() && !g.declaredMenu.equals(menu.getClass().getName())) {
            g.note(g.name + " clicked in " + lazuria.multiplayer.rules.PlainText.logged(g.declaredMenu) + " but has " + menu.getClass().getName() + " open");
            refuse(g, packet, window);
            return;
        }
        if (ClickRange.outside(packet.slot, packet.clickData, menu.slots.size())) {
            // the official menu fails at the index before it changes anything, and the error ends the guest's
            // connection (rule menus.click-range)
            g.failPacket(ClickRange.error(packet.slot, menu.slots.size()));
            return;
        }
        tellPending(p);
        boolean crafting = packet.slot >= 0 && packet.slot < menu.slots.size()
                && menu.getSlot(packet.slot) instanceof CraftingResultSlot;
        java.util.Map<String, Long> before = g.host.conservation.beforeClick(crafting);
        ItemStack in = packet.slot >= 0 && packet.slot < menu.slots.size() ? menu.getSlot(packet.slot).getItem() : null;
        boolean modMenu = g.host.settings.modded && lazuria.multiplayer.game.modcode.SideSplit.modClass(menu.getClass());
        p.effects.begin(modMenu, packet.slot, packet.quickMove, in == null ? 0 : in.id);
        ItemStack[] result = new ItemStack[1];
        g.host.as(p, () -> result[0] = menu.onClickSlot(packet.slot, packet.clickData, packet.quickMove, p));
        if (WireStacks.same(packet.item, result[0]) && packet.quickMove && g.host.settings.modded) {
            p.inFlight.begin();
            p.quantityOnly = true;
            MenuUpdates.tell(p, menu);
            p.quantityOnly = false;
            if (p.inFlight.crossed(menu.networkId, g.host.ticks)) {
                refuse(g, packet, window); // the move stands; the guest gets the whole menu (rule menus.crossed-move)
            } else {
                g.send(new InventoryMenuConfirmPacket(window, packet.interactionId, true));
                tellEffects(p, menu);
            }
        } else if (WireStacks.same(packet.item, result[0])) {
            g.send(new InventoryMenuConfirmPacket(window, packet.interactionId, true));
            // the client predicted the click: neither its slots nor its cursor are echoed (rule menus.use-echo)
            p.quantityOnly = true;
            MenuUpdates.tell(p, menu);
            p.quantityOnly = false;
            tellEffects(p, menu);
        } else {
            refuse(g, packet, window);
        }
        g.host.conservation.moved(g.name + " click " + packet.slot + " in " + menu.getClass().getName(), before, crafting);
    }

    private static void tellEffects(GuestPlayer p, InventoryMenu menu) {
        for (int slot : p.effects.untold()) {
            StackData.send(p.guest, slotPacket(menu.networkId, slot, menu.getSlot(slot).getItem()));
        }
        p.effects.begin(false, 0, false, 0);
    }

    /**
     * What the host changed in the guest's menu since its last look goes out before the guest's own act (rule
     * {@code menus.pending-first}). The act's changes are not echoed, and the look that hides them hid these too: an
     * item picked up, or a machine's product, in the tick of a click never showed. The official server has the same
     * gap. Only a host without mods keeps its packets unchanged.
     */
    public static void tellPending(GuestPlayer p) {
        if (p.guest.host.settings.modded) {
            MenuUpdates.tell(p, p.menu);
        }
    }

    /**
     * The menu of a vanilla menu screen, built as the guest's client builds it when the host's open arrives: mods
     * that add slots while a menu screen is built (Tam's Backpacks' 18 backpack slots) add them on both sides, so
     * the guest's slot indexes are the host's (rule menus.screen-slots).
     */
    public static InventoryMenu screenMenu(InventoryMenuScreen screen) {
        return screen.menu;
    }

    /**
     * A guest opens its own copy of a menu with the action that opened it on the host, and learns the
     * host's window id only when the host's menu message arrives; until then its copy is window 0.
     * A click in window 0 while the guest has declared the same menu class the host has open is a
     * click in that menu, made before the id arrived, so it is taken as one instead of dropped.
     */
    public static boolean pending(Guest g, int menuId, InventoryMenu menu) {
        return menuId == 0 && menu.networkId != 0 && g.declaredMenu.equals(menu.getClass().getName());
    }

    private static void refuse(Guest g, InventoryMenuClickSlotPacket packet, int window) {
        g.send(new InventoryMenuConfirmPacket(window, packet.interactionId, false));
        g.refused.put(g.player.menu, packet.interactionId);
        g.lateRefusal.clickRefused(g.host.ticks);
        g.player.sendContent(g.player.menu);
    }

    public static void close(Guest g) {
        GuestPlayer p = g.player;
        java.util.Map<String, Long> before = g.host.conservation.totals();
        String menu = p.menu.getClass().getName();
        boolean other = p.menu != p.playerMenu;
        g.host.as(p, p::closeMenu);
        if (g.lateRefusal.answerLost(g.host.ticks) && other && g.host.settings.modded) {
            p.sendContent(p.playerMenu);
        }
        g.host.conservation.moved(g.name + " close of " + menu, before, false);
    }

    /**
     * A screen opening while a guest's action runs: a menu screen is that guest's menu, kept on the
     * host and mirrored, and so is the menu a mod's own container screen holds (a screen that is not a
     * menu screen but keeps its menu in a field, as Forestry's do, and makes it the player's as it opens);
     * any screen is kept off the host's own display. Closing a screen closes the guest's menu.
     */
    public static boolean captured(Host host, Screen screen) {
        GuestPlayer p = host.context;
        if (p == null) {
            return false;
        }
        InventoryMenu held = screen instanceof InventoryMenuScreen ? ((InventoryMenuScreen) screen).menu
                : heldMenu(screen);
        // Adopting a new menu can close the screen whose button opened it.
        MenuBlock origin = screen == null ? null : MenuBlock.of(p);
        if (held != null) {
            adopt(p, held, origin);
        } else if (screen == null && p.menu != p.playerMenu) {
            int id = p.menu.networkId;
            p.closeMenu();
            p.guest.send(new CloseInventoryMenuPacket(id));
        }
        if (screen == null) {
            HostScreens.closed(p.guest);
        } else {
            HostScreens.opened(p, screen, origin);
            if (held == null) {
                HostScreens.tellAlone(p, screen);
            }
        }
        return true;
    }

    /** The menu a screen that is not a menu screen keeps in an instance field of its own classes, else null. */
    static InventoryMenu menuOf(Screen screen) {
        return screen instanceof InventoryMenuScreen ? ((InventoryMenuScreen) screen).menu : heldMenu(screen);
    }

    private static InventoryMenu heldMenu(Screen screen) {
        for (Class<?> type = screen == null ? Screen.class : screen.getClass(); type != Screen.class;
                type = type.getSuperclass()) {
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
                if (InventoryMenu.class.isAssignableFrom(field.getType())
                        && !java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    try {
                        field.setAccessible(true);
                        Object menu = field.get(screen);
                        if (menu != null) {
                            return (InventoryMenu) menu;
                        }
                    } catch (IllegalAccessException | RuntimeException unreadable) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /** Makes the guest a listener of the menu and sends its whole content, as the original server does. */
    public static void listen(GuestPlayer p, InventoryMenu opened) {
        if (!opened.listeners.contains(p)) {
            listeners(opened).add(p);
        }
        p.sendContent(opened);
        // the original's menu remembers no stack yet when its listener is added, so the pass that follows
        // the whole window sends each stack the window holds once more (rule menus.open-order)
        p.sent.forget(opened);
        MenuUpdates.tell(p, opened);
    }

    public static void sendContent(GuestPlayer p, InventoryMenu opened) {
        InventoryMenuContentPacket content = new InventoryMenuContentPacket();
        content.menuId = opened.networkId;
        int size = opened.slots.size();
        content.items = new ItemStack[beyond(p.guest, opened, size - 1) ? p.guest.declaredSlots : size];
        for (int i = 0; i < content.items.length; i++) {
            content.items[i] = ItemStack.copyOf(((net.minecraft.inventory.slot.InventorySlot) opened.slots.get(i)).getItem());
        }
        StackData.send(p.guest, content);
        // what went out as single slots stays the record: the original's next pass compares against its own
        // memory, which a whole window leaves as it was (a refused click's resend echoes its slots next tick)
        sendCursor(p);
    }

    /**
     * A slot the guest's own copy of this menu does not have: a mod's client-side menu may hold fewer
     * slots than the host's (a settings screen with none), and the original client fails on a slot
     * packet past its list, so such a slot is never sent.
     */
    public static boolean beyond(Guest g, InventoryMenu menu, int slot) {
        return menu != g.player.playerMenu && g.declaredSlots >= 0 && g.declaredMenu.equals(menu.getClass().getName())
                && slot >= g.declaredSlots;
    }

    public static InventoryMenuSlotContentPacket slotPacket(int menuId, int slot, ItemStack stack) {
        InventoryMenuSlotContentPacket packet = new InventoryMenuSlotContentPacket();
        packet.menuId = menuId;
        packet.slot = slot;
        packet.item = ItemStack.copyOf(stack);
        return packet;
    }

    /**
     * Runs what a guest's message to its mod does on the host, and shows the guest the stack on its cursor when that
     * changed it (rule {@code menus.cursor-told}). No slot holds the cursor, so no look at the menu tells of it.
     */
    public static void message(GuestPlayer p, Runnable act) {
        message(p, p.guest.screen, act);
    }

    /** A key handler checks the current screen. While closing, it still needs the one being removed. */
    static void message(GuestPlayer p, Screen screen, Runnable act) {
        ItemStack before = ItemStack.copyOf(p.inventory.getCursorItem());
        net.minecraft.client.Minecraft mc = p.guest.host.mc;
        Screen shown = mc.screen;
        mc.screen = screen;
        try {
            act.run();
        } finally {
            mc.screen = shown;
        }
        ItemStack now = p.inventory.getCursorItem();
        if (!WireStacks.same(before, now) || !java.util.Arrays.equals(StackData.of(before), StackData.of(now))) {
            sendCursor(p);
        }
    }

    static void sendCursor(GuestPlayer p) {
        StackData.send(p.guest, slotPacket(-1, -1, p.inventory.getCursorItem()));
    }

    @SuppressWarnings("unchecked")
    static java.util.List<Object> listeners(net.minecraft.inventory.menu.InventoryMenu menu) {
        return (java.util.List<Object>) menu.listeners;
    }

    /** A menu the game opened for the guest: the guest's client opens it too, and gets its content. */
    public static void open(GuestPlayer p, InventoryMenu opened, int type, String title, int size) {
        if (p.menu != p.playerMenu) {
            p.closeMenu();
        }
        OpenInventoryMenuPacket packet = new OpenInventoryMenuPacket();
        packet.menuId = p.nextWindowId();
        packet.type = type;
        packet.displayName = title;
        packet.size = size;
        p.guest.send(packet);
        opened.networkId = packet.menuId;
        p.menu = opened;
        MenuBlock origin = MenuBlock.of(p);
        if (p.guest.host.plugins != null && p.guest.host.plugins.active()) {
            p.guest.menuBlock = origin == null ? null : origin.at;
        }
        p.guest.menuMachine = MenuBlock.machine(opened, origin);
        p.listen(opened);
    }

    /** A furnace's menu; the original server's sends its three bars to a new listener (rule menus.open-order). */
    public static void openFurnace(GuestPlayer p, net.minecraft.block.entity.FurnaceBlockEntity furnace) {
        InventoryMenu menu = screenMenu(new net.minecraft.client.gui.screen.inventory.menu.FurnaceScreen(p.inventory,
                furnace));
        open(p, menu, 2, furnace.getInventoryName(), furnace.getSize());
        p.onDataChanged(menu, 0, furnace.cookTime);
        p.onDataChanged(menu, 1, furnace.fuelTime);
        p.onDataChanged(menu, 2, furnace.totalFuelTime);
    }

    /** A menu a mod opened for this guest: the guest's client opened its own copy; it learns the id. */
    private static void adopt(GuestPlayer p, InventoryMenu opened, MenuBlock origin) {
        if (p.menu != p.playerMenu && p.menu != opened) {
            p.closeMenu();
        }
        opened.networkId = p.nextWindowId();
        p.menu = opened;
        p.guest.menuBlock = origin == null ? null : origin.at;
        p.guest.menuMachine = MenuBlock.machine(opened, origin);
        p.guest.send(SyncPacket.menu(opened.networkId, opened.getClass().getName(), p.guest.lastUse,
                ForgeMenus.forgeMenuOf(p)));
        p.listen(opened);
    }
}
