package lazuli.loader.adapter.host.game;

import java.util.List;
import lazuli.loader.core.Hooks;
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
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.network.packet.InventoryMenuDataPacket;
import net.minecraft.network.packet.OpenInventoryMenuPacket;
import net.minecraft.world.World;

/**
 * A guest in the host's world: a player entity of the client's own player class, so the game's
 * single-player code (and every mod that reads "the local player") runs for it while the host points
 * the player context at it. Its position comes from the guest's movement packets; its own tick runs
 * when one arrives, as an original server's player does. Menus it opens are mirrored to the guest.
 */
public final class GuestPlayer extends ClientPlayerEntity implements InventoryMenuListener {
    /** The event a guest's own tick fires, with the player context on that guest: (player, game). */
    public static final String GUEST_TICK = "hosting.guest-tick";
    /** The original server's player eye height, above its y (its feet). */
    private static final double SERVER_EYE_HEIGHT = 1.62;
    final Guest guest;
    /** Slot changes the guest already predicted (a click it sent) are not echoed. */
    boolean quantityOnly;
    /** What the guest's client was last sent per slot, compared as the protocol carries stacks. */
    final WireStacks sent = new WireStacks();
    private int windowId;

    /**
     * A guest player. Building one runs the client's player class, whose mods may point the game's
     * camera at "the local player" they just built; the camera stays where it was.
     */
    static GuestPlayer create(Minecraft minecraft, World world, Guest guest) {
        net.minecraft.entity.mob.MobEntity camera = minecraft.camera;
        GuestPlayer player = new GuestPlayer(minecraft, world, guest);
        minecraft.camera = camera;
        return player;
    }

    /** The equipment stacks last sent to watchers, compared by identity as the official server does. */
    private final net.minecraft.item.ItemStack[] shownEquipment = new net.minecraft.item.ItemStack[5];

    private GuestPlayer(Minecraft minecraft, World world, Guest guest) {
        super(minecraft, world, new Session(guest.name, "-"), world.dimension.id);
        this.guest = guest;
        this.input = new Input();
        this.name = guest.name;
    }

    /**
     * The world's tick: menus, then the equipment its watchers see, as the official server's player
     * tick sends it: a slot whose stack is another object than the one last sent goes out. Movement,
     * pickups and damage timers tick with the guest's packets.
     */
    @Override
    public void tick() {
        menu.updateListeners();
        if (menu != playerMenu && !menu.isValid(this)) {
            closeMenu();
            guest.send(new net.minecraft.network.packet.CloseInventoryMenuPacket(0));
        }
        for (int slot = 0; slot < shownEquipment.length; slot++) {
            net.minecraft.item.ItemStack stack = EntityViews.stack(this, slot);
            if (stack != shownEquipment[slot]) {
                shownEquipment[slot] = stack;
                guest.realm().entities.toWatchers(this, EntityViews.equipment(this, slot), false);
            }
        }
    }

    /**
     * The guest's own tick, driven by a movement packet, with the player context on this guest: mod
     * code in the player's tick (player bases, armour and accessory effects) reads it as the local player.
     * Then {@code hosting.guest-tick} (this player, the game), still in that context: a per-mod patch
     * runs there the player part of a mod's tick hook that the hook runs only for the local player.
     */
    void movedTick() {
        guest.host.as(this, () -> {
            super.tick();
            if (!removed) {
                Hooks.fire(GUEST_TICK, this, guest.host.mc);
            }
        });
        if (guest.player == this) {
            guest.afterMoveTick();
        }
    }

    @Override
    public void aiTick() {
    }

    /**
     * The motion of the guest's last riding move waits for its vehicle's tick: the official server
     * ticks the vehicle right after it takes that move, before the world's tick zeroes the rider's
     * motion. Set by {@link GuestMotion}.
     */
    boolean heldRiderMotion;

    @Override
    public void rideTick() {
        double vx = velocityX;
        double vz = velocityZ;
        boolean held = heldRiderMotion;
        heldRiderMotion = false;
        super.rideTick();
        if (held && vehicle != null) {
            velocityX = vx;
            velocityZ = vz;
        }
    }

    /**
     * A guest's death runs the player class's death code (mods' player bases) in that guest's player
     * context, wherever it is caught (a mob's hit in the world's tick): code that resets what "the
     * local player's" client draws (the Moon mod's terrain texture) changes the guest context's copy,
     * not the host's display.
     */
    @Override
    public void die(Entity killer) {
        // a mod's death hook that throws: the game's own part it skipped, the items dropped and the death shown
        Runnable death = () -> guest.host.logins.deaths.die(name, () -> super.die(killer), () -> {
            inventory.dropAll();
            world.doEntityEvent(this, (byte) 3);
        });
        if (guest.host.context == this) {
            death.run();
        } else {
            guest.host.as(this, death);
        }
    }

    /**
     * Item pickup and portals, as the player's own tick does; no input, no camera. A portal takes
     * the guest across the way single player takes its player, through the player class's own tick
     * (the host turns the game's world switch into a move between its worlds).
     */
    @Override
    public void mobTick() {
        if (health <= 0) {
            return;
        }
        BlockContact.touch(this);
        if (inPortal) {
            portalTime += 0.0125f;
            if (portalTime >= 1.0f) {
                travel();
                return;
            }
            inPortal = false;
        } else {
            portalTime = Math.max(0.0f, portalTime - 0.05f);
        }
        if (portalCooldown > 0) {
            portalCooldown--;
        }
        List<?> near = world.getEntities(this, shape.grown(1.0, 0.0, 1.0));
        for (Object e : near) {
            Entity entity = (Entity) e;
            if (!entity.removed) {
                entity.onPlayerCollision(this);
            }
        }
        GuestReplay.living(guest.host, this, () -> super.mobTick());
    }

    /**
     * The last step in a portal runs the player class's own tick, which is where the game travels
     * (a nether portal, or a mod's portal that a mod's player class sends to its own dimension). A
     * tick that did not travel leaves the player where its packets put it.
     */
    private void travel() {
        net.minecraft.world.World before = world;
        double[] at = {x, y, z, velocityX, velocityY, velocityZ};
        portalTime = 1.0f - 0.0125f;
        inPortal = true;
        super.mobTick();
        if (world == before) {
            setPosition(at[0], at[1], at[2]);
            velocityX = at[3];
            velocityY = at[4];
            velocityZ = at[5];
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
        guest.realm().entities.pickedUp(item, this);
        menu.updateListeners();
    }

    /**
     * A guest's drop leaves 1.32 above its feet, as an original server's player drops (its y is its
     * feet, its eye height 1.62). This player keeps the client's eye level in y and the client's
     * eye height (0.12), which put the drop at 1.44 above the feet: lowered by the difference. It
     * used to be lowered by the whole eye level, into the block under the feet, where items thrown
     * together were pushed out in random order and picked up so.
     */
    @Override
    public void spawnItem(net.minecraft.entity.ItemEntity item) {
        item.setPosition(item.x, item.y - getEyeHeight() + SERVER_EYE_HEIGHT - eyeHeight, item.z);
        world.addEntity(item);
    }

    /** A guest who lies down: watchers and the guest see it, as the official server's player shows them. */
    @Override
    public net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus trySleep(int x, int y, int z) {
        net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus result = super.trySleep(x, y, z);
        if (result == net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus.OK && guest != null) {
            net.minecraft.network.packet.PlayerSleepPacket sleep = new net.minecraft.network.packet.PlayerSleepPacket();
            sleep.id = networkId;
            sleep.x = x;
            sleep.y = y;
            sleep.z = z;
            guest.realm().entities.toWatchers(this, sleep, false);
            guest.place();
            guest.send(sleep);
        }
        return result;
    }

    /** Leaving a bed: the leave-bed animation to everyone who sees it, then the guest's place. */
    @Override
    public void wakeUp(boolean resetTimer, boolean update, boolean setSpawn) {
        if (guest != null && isSleeping()) {
            guest.realm().entities.toWatchers(this, new net.minecraft.network.packet.EntityAnimationPacket(this, 3), true);
        }
        super.wakeUp(resetTimer, update, setSpawn);
        if (guest != null && guest.player == this) {
            guest.place();
        }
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
            GuestMenus.listeners(opened).add(this);
        }
        sendContent(opened);
        opened.updateListeners();
    }

    void sendContent(InventoryMenu opened) {
        GuestMenus.sendContent(this, opened);
    }

    @Override
    public void onSlotChanged(InventoryMenu changed, int slot, ItemStack stack) {
        if (!sent.changed(changed, slot, stack) || changed.getSlot(slot) instanceof CraftingResultSlot || quantityOnly) {
            return;
        }
        guest.send(GuestMenus.slotPacket(changed.networkId, slot, stack));
    }

    @Override
    public void onDataChanged(InventoryMenu changed, int id, int value) {
        InventoryMenuDataPacket packet = new InventoryMenuDataPacket();
        packet.menuId = changed.networkId;
        packet.dataId = id;
        packet.value = value;
        guest.send(packet);
    }
}
