package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.Input;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.ChestMenu;
import net.minecraft.inventory.menu.CraftingTableMenu;
import net.minecraft.inventory.menu.DispenserMenu;
import net.minecraft.inventory.menu.FurnaceMenu;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.menu.InventoryMenuListener;
import net.minecraft.inventory.slot.CraftingResultSlot;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.InventoryMenuContentPacket;
import net.minecraft.network.packet.InventoryMenuDataPacket;
import net.minecraft.network.packet.InventoryMenuSlotContentPacket;
import net.minecraft.network.packet.OpenInventoryMenuPacket;
import net.minecraft.world.World;

/**
 * A guest in the host's world: a player entity of the client's own player class, so the game's
 * single-player code (and every mod that reads "the local player") runs for it while the host points
 * the player context at it. Its position comes from the guest's movement packets; its own tick runs
 * when one arrives, as an original server's player does. Menus it opens are mirrored to the guest.
 */
public final class GuestPlayer extends ClientPlayerEntity implements InventoryMenuListener {
    final Guest guest;
    /** Slot changes the guest already predicted (a click it sent) are not echoed. */
    boolean quantityOnly;
    private int windowId;

    GuestPlayer(Minecraft minecraft, World world, Guest guest) {
        super(minecraft, world, new Session(guest.name, "-"), world.dimension.id);
        this.guest = guest;
        this.input = new Input();
        this.name = guest.name;
    }

    /** The world's tick: menus only. Movement, pickups and damage timers tick with the guest's packets. */
    @Override
    public void tick() {
        if (portalCooldown > 0) {
            portalCooldown--;
        }
        menu.updateListeners();
        if (menu != playerMenu && !menu.isValid(this)) {
            closeMenu();
            guest.send(new net.minecraft.network.packet.CloseInventoryMenuPacket(0));
        }
    }

    /**
     * The guest's own tick, driven by a movement packet, with the player context on this guest: mod
     * code in the player's tick (player bases, armour and accessory effects) reads it as the local player.
     */
    void movedTick() {
        guest.host.as(this, super::tick);
    }

    @Override
    public void aiTick() {
    }

    /** Item pickup, as the player's own tick does; no input, no portal, no camera. */
    @Override
    public void mobTick() {
        if (health <= 0) {
            return;
        }
        List<?> near = world.getEntities(this, shape.grown(1.0, 0.0, 1.0));
        for (Object e : near) {
            Entity entity = (Entity) e;
            if (!entity.removed) {
                entity.onPlayerCollision(this);
            }
        }
    }

    @Override
    public void openChestMenu(Inventory inventory) {
        open(new ChestMenu(this.inventory, inventory), 0, inventory.getInventoryName(), inventory.getSize());
    }

    @Override
    public void openCraftingTableMenu(int x, int y, int z) {
        open(new CraftingTableMenu(inventory, world, x, y, z), 1, "Crafting", 9);
    }

    @Override
    public void openFurnaceMenu(FurnaceBlockEntity furnace) {
        open(new FurnaceMenu(inventory, furnace), 2, furnace.getInventoryName(), furnace.getSize());
    }

    @Override
    public void openDispenserMenu(DispenserBlockEntity dispenser) {
        open(new DispenserMenu(inventory, dispenser), 3, dispenser.getInventoryName(), dispenser.getSize());
    }

    @Override
    public void closeMenu() {
        menu.close(this);
        menu = playerMenu;
        guest.menuBlock = null;
    }

    @Override
    public void pickUp(Entity item, int count) {
        guest.host.entities.pickedUp(item, this);
        menu.updateListeners();
    }

    /**
     * A guest's drop leaves from its feet plus the player's eye offset, as an original server's
     * player (whose y is its feet) drops: this player keeps the client's eye height in y.
     */
    @Override
    public void spawnItem(net.minecraft.entity.ItemEntity item) {
        item.setPosition(item.x, item.y - eyeHeight, item.z);
        world.addEntity(item);
    }

    @Override
    public void addMessage(String message) {
        guest.send(new ChatMessagePacket(message));
    }

    @Override
    public void addRespawnParticles() {
    }

    /** A vanilla menu type the guest's client builds itself from {@code type}. */
    private void open(InventoryMenu opened, int type, String title, int size) {
        if (menu != playerMenu) {
            closeMenu();
        }
        OpenInventoryMenuPacket packet = new OpenInventoryMenuPacket();
        packet.menuId = nextWindowId();
        packet.type = type;
        packet.displayName = title;
        packet.size = size;
        guest.send(packet);
        opened.networkId = packet.menuId;
        menu = opened;
        listen(opened);
    }

    /** A menu a mod opened for this guest: the guest's client opened its own copy; it learns the id. */
    void adopt(InventoryMenu opened) {
        if (menu != playerMenu && menu != opened) {
            closeMenu();
        }
        opened.networkId = nextWindowId();
        menu = opened;
        guest.menuBlock = guest.lastUse[0] == Use.BLOCK ? guest.lastUse : null;
        guest.send(SyncPacket.menu(opened.networkId, opened.getClass().getName(), guest.lastUse));
        listen(opened);
    }

    int nextWindowId() {
        windowId = windowId % 100 + 1;
        return windowId;
    }

    /** Becomes a listener of the menu and sends its whole content, as the original server does. */
    void listen(InventoryMenu opened) {
        if (!opened.listeners.contains(this)) {
            listeners(opened).add(this);
        }
        sendContent(opened);
        opened.updateListeners();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listeners(InventoryMenu menu) {
        return (List<Object>) menu.listeners;
    }

    void sendContent(InventoryMenu opened) {
        List<ItemStack> items = new ArrayList<>();
        for (Object slot : opened.slots) {
            items.add(((InventorySlot) slot).getItem());
        }
        InventoryMenuContentPacket content = new InventoryMenuContentPacket();
        content.menuId = opened.networkId;
        content.items = new ItemStack[items.size()];
        for (int i = 0; i < items.size(); i++) {
            content.items[i] = ItemStack.copyOf(items.get(i));
        }
        guest.send(content);
        sendCursor();
    }

    void sendCursor() {
        guest.send(slotPacket(-1, -1, inventory.getCursorItem()));
    }

    @Override
    public void onSlotChanged(InventoryMenu changed, int slot, ItemStack stack) {
        if (changed.getSlot(slot) instanceof CraftingResultSlot || quantityOnly) {
            return;
        }
        guest.send(slotPacket(changed.networkId, slot, stack));
    }

    @Override
    public void onDataChanged(InventoryMenu changed, int id, int value) {
        InventoryMenuDataPacket packet = new InventoryMenuDataPacket();
        packet.menuId = changed.networkId;
        packet.dataId = id;
        packet.value = value;
        guest.send(packet);
    }

    static InventoryMenuSlotContentPacket slotPacket(int menuId, int slot, ItemStack stack) {
        InventoryMenuSlotContentPacket packet = new InventoryMenuSlotContentPacket();
        packet.menuId = menuId;
        packet.slot = slot;
        packet.item = ItemStack.copyOf(stack);
        return packet;
    }
}
