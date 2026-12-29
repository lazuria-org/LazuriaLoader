package lazuria.multiplayer.game.guest;

import java.util.List;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.menus.GuestMenus;
import lazuria.multiplayer.game.menus.MenuUpdates;
import lazuria.multiplayer.game.menus.MenuData;
import lazuria.multiplayer.game.menus.WireStacks;
import lazuria.multiplayer.game.modcode.GuestReplay;
import lazuria.multiplayer.game.world.ChunkResidency;
import net.minecraft.block.entity.DispenserBlockEntity;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.client.entity.mob.player.Input;
import net.minecraft.client.gui.screen.inventory.menu.ChestScreen;
import net.minecraft.client.gui.screen.inventory.menu.CraftingTableScreen;
import net.minecraft.client.gui.screen.inventory.menu.DispenserScreen;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.menu.InventoryMenuListener;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.ChatMessagePacket;
import net.minecraft.world.World;

/**
 * A guest in the host's world: a player entity of the client's own player class, so the game's
 * single-player code (and every mod that reads "the local player") runs for it while the host points
 * the player context at it. Its position comes from the guest's movement packets; its own tick runs
 * when one arrives, as an original server's player does. Menus it opens are mirrored to the guest.
 */
public final class GuestPlayer extends ClientPlayerEntity implements InventoryMenuListener, lazuria.multiplayer.modcode.ModPlayerSight.Body {
    /** The event a guest's own tick fires, with the player context on that guest: (player, game). */
    public static final String GUEST_TICK = "hosting.guest-tick";
    /** The original server's player eye height, above its y (its feet). */
    public static final float SERVER_EYE_HEIGHT = 1.62f;
    public final Guest guest;
    public final GuestReplay replay = new GuestReplay();
    /** Slot changes the guest already predicted (a click it sent) are not echoed. */
    public boolean quantityOnly;
    /** What the guest's client was last sent per slot, compared as the protocol carries stacks. */
    public final WireStacks sent = new WireStacks();
    /** What it was told of a moment ago, which a click of its own may cross. */
    public final lazuria.multiplayer.rules.SlotsInFlight inFlight = new lazuria.multiplayer.rules.SlotsInFlight();
    public final lazuria.multiplayer.rules.DroppedOnce droppedOnce = new lazuria.multiplayer.rules.DroppedOnce();
    /** What a click of its own did in a mod's menu besides what its client shows. */
    public final lazuria.multiplayer.rules.ClickEffects effects = new lazuria.multiplayer.rules.ClickEffects();
    private int windowId;

    /** The equipment stacks last sent to watchers, compared by identity as the official server does. */
    public final net.minecraft.item.ItemStack[] shownEquipment = new net.minecraft.item.ItemStack[5];

    GuestPlayer(Minecraft minecraft, World world, Guest guest) {
        super(minecraft, world, new Session(guest.name, "-"), world.dimension.id);
        this.guest = guest;
        this.input = new Input();
        this.name = guest.name;
        // the official server's player: its y is its feet (rule guest.feet-y); the client's constructor
        // placed it with the eye offset, and its box stays there until the next move, as there
        this.eyeHeight = 0.0f;
        // nor a step up: the official server's player has no step height, its moves climb only by the y sent
        this.stepHeight = 0.0f;
    }

    /** Something set its place since {@link GuestMotion} last looked: in its own tick, only a mod's code does. */
    boolean placed;

    @Override
    public void setPosition(double x, double y, double z) {
        placed = true;
        super.setPosition(x, y, z);
    }

    /** Waking up keeps the y at the feet, as the official server's player. */
    @Override
    public void setEyeHeight() {
        eyeHeight = 0.0f;
    }

    @Override
    public void resetPos() {
        super.resetPos();
        eyeHeight = 0.0f;
    }

    /**
     * The official server's player falls only by the moves its client reports ({@link #fall}): its own
     * moves (its tick's, a move check's) count no fall.
     */
    @Override
    public void checkFallDamage(double dy, boolean onGround) {
    }

    /** A move the client reported: its height change and whether it landed count toward a fall. */
    void fall(double dy, boolean onGround) {
        super.checkFallDamage(dy, onGround);
    }

    /** For a mod's question (rule {@code mods.player-eye-y}): single player's height for a moment. */
    @Override
    public double[] rise() {
        double[] feet = {y, lastY, prevY};
        y += SERVER_EYE_HEIGHT;
        lastY += SERVER_EYE_HEIGHT;
        prevY += SERVER_EYE_HEIGHT;
        eyeHeight = SERVER_EYE_HEIGHT;
        return feet;
    }

    @Override
    public void stand(double[] feet) {
        y = feet[0];
        lastY = feet[1];
        prevY = feet[2];
        eyeHeight = 0.0f;
    }

    /** The official server's player's eyes: what it throws, drops and sees starts there. */
    @Override
    public float getEyeHeight() {
        return SERVER_EYE_HEIGHT;
    }

    /**
     * The world's tick: menus, then the equipment its watchers see ({@link GuestBody#equipment}).
     * Movement, pickups and damage timers tick with the guest's packets.
     */
    @Override
    public void tick() {
        spawnShield = Math.max(0, spawnShield - 1);
        MenuUpdates.tell(this, menu);
        GuestBody.equipment(this, shownEquipment);
    }

    /**
     * The guest's own tick, driven by a movement packet, with the player context on this guest: mod
     * code in the player's tick (player bases, armour and accessory effects) reads it as the local player.
     * Then {@code hosting.guest-tick} (this player, the game), still in that context: a per-mod patch
     * runs there the player part of a mod's tick hook that the hook runs only for the local player.
     */
    void movedTick() {
        GuestBody.closeInvalidMenu(this);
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
        GuestBody.swingTick(this); // the player's own action tick, without the client player's local input
    }

    /** The client player's push out of a block it stands in is the client's own: the official server's player has none. */
    @Override
    public boolean pushAwayFrom(double x, double y, double z) {
        return false;
    }

    /** The official server's player answers PvP from the server's setting: a hit between players calls wolves with it on. */
    @Override
    public boolean pvpEnabled() {
        return guest.host.settings.pvp;
    }

    /** A statistic the player gained: its guest's ({@link GuestBody#stat}). */
    @Override
    public void incrementStat(net.minecraft.stat.Stat stat, int amount) {
        GuestBody.stat(this, stat, amount);
    }

    /**
     * Getting in or out of a vehicle: the official server's player tells only its own client, then
     * places it (rule {@code guest.server-player}).
     */
    @Override
    public void startRiding(Entity vehicle) {
        super.startRiding(vehicle);
        GuestBody.placed(this, EntityViews.ride(this));
    }

    /** The official server's player swings only when it is not swinging yet, and shows it (rule players.swing). */
    @Override
    public void swingArm() {
        if (!swingArm) {
            super.swingArm();
            GuestBody.swung(this);
        }
    }

    /** The official server's new player takes no damage for its first 60 ticks (rule guest.server-player). */
    int spawnShield = 60;

    @Override
    public boolean takeDamage(Entity attacker, int amount) {
        return spawnShield <= 0 && !GuestBody.pvpRefused(this, attacker) && !GuestReplay.hitMuted(this, attacker)
                && super.takeDamage(attacker, amount);
    }

    /** A guest's death: the official server's player's ({@link GuestBody#die}). */
    @Override
    public void die(Entity killer) {
        GuestBody.die(this, killer, () -> super.die(killer));
    }

    /**
     * Item pickup and portals, as the player's own tick does; no input, no camera. A portal takes
     * the guest across the way single player takes its player, through the player class's own tick
     * (the host turns the game's world switch into a move between its worlds).
     */
    @Override
    public void mobTick() {
        if (health <= 0) { // the official dead player's living update still runs its motion (rule players.dead-motion)
            GuestReplay.living(guest.host, this, () -> super.mobTick(), () -> { });
            return;
        }
        BlockContact.touch(this);
        if (inPortal) {
            guest.inPortal = true;
            portalTime += 0.0125f;
            if (portalTime >= 1.0f) {
                travelPending = true; // the official player travels after its chunk, at its tick's end
                return;
            }
            inPortal = false;
        } else {
            portalTime = Math.max(0.0f, portalTime - 0.05f);
        }
        portalCooldown = Math.max(0, portalCooldown - 1);
        Runnable touch = () -> {
            if (GuestReplay.collided(this)) {
                return;
            }
            List<?> near = world.getEntities(this, shape.grown(1.0, 0.0, 1.0));
            for (Object e : near) {
                Entity entity = (Entity) e;
                if (!entity.removed) {
                    entity.onPlayerCollision(this);
                }
            }
        };
        if (!GuestReplay.living(guest.host, this, () -> super.mobTick(), touch)) {
            touch.run();
        }
    }

    /**
     * The last step in a portal runs the player class's own tick, which is where the game travels
     * (a nether portal, or a mod's portal that a mod's player class sends to its own dimension). A
     * tick that did not travel leaves the player where its packets put it.
     */
    /** A portal trip due at the end of the guest's own tick (rule {@code dimensions.portal-order}). */
    boolean travelPending;

    void travel() {
        net.minecraft.world.World before = world;
        double[] at = {x, y, z, velocityX, velocityY, velocityZ};
        portalTime = 1.0f - 0.0125f;
        inPortal = true;
        ChunkResidency.loadingWhile(() -> super.mobTick());
        if (world == before) {
            setPosition(at[0], at[1], at[2]);
            velocityX = at[3];
            velocityY = at[4];
            velocityZ = at[5];
        }
    }

    @Override
    public void openChestMenu(Inventory inventory) {
        open(GuestMenus.screenMenu(new ChestScreen(this.inventory, inventory)), 0, inventory.getInventoryName(),
                inventory.getSize());
    }

    @Override
    public void openCraftingTableMenu(int x, int y, int z) {
        open(GuestMenus.screenMenu(new CraftingTableScreen(inventory, world, x, y, z)), 1, "Crafting", 9);
    }

    @Override
    public void openFurnaceMenu(FurnaceBlockEntity furnace) {
        GuestMenus.openFurnace(this, furnace);
    }

    @Override
    public void openDispenserMenu(DispenserBlockEntity dispenser) {
        open(GuestMenus.screenMenu(new DispenserScreen(inventory, dispenser)), 3, dispenser.getInventoryName(),
                dispenser.getSize());
    }

    @Override
    public void closeMenu() {
        droppedOnce.closing(guest.host.ticks);
        lazuria.multiplayer.game.menus.HostScreens.closed(guest); // its screen's closing code first, as single player's
        MenuUpdates.close(this);
        guest.menuBlock = null;
        guest.menuMachine = null;
    }

    @Override
    public void pickUp(Entity item, int count) {
        guest.realm().entities.pickedUp(item, this);
    }

    /** A guest's drop leaves 1.32 above its feet, as an original server's player drops. */
    @Override
    public void spawnItem(net.minecraft.entity.ItemEntity item) {
        if (!droppedOnce.fell(item.item, guest.host.ticks)) { // rule menus.dropped-once
            world.addEntity(item);
        }
    }

    /** A guest who lies down: watchers and the guest see it ({@link GuestBody#slept}). */
    @Override
    public net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus trySleep(int x, int y, int z) {
        net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus result = super.trySleep(x, y, z);
        if (result == net.minecraft.entity.mob.player.PlayerEntity__SleepAllowedStatus.OK && guest != null) {
            GuestBody.slept(this, x, y, z);
        }
        return result;
    }

    /** Leaving a bed: the leave-bed animation to everyone who sees it, then the guest's place. */
    @Override
    public void wakeUp(boolean resetTimer, boolean update, boolean setSpawn) {
        GuestBody.wake(this, () -> super.wakeUp(resetTimer, update, setSpawn));
    }

    @Override
    public void addMessage(String message) {
        guest.send(new ChatMessagePacket(net.minecraft.locale.Language.getInstance().translate(message)));
    }

    @Override
    public void addRespawnParticles() {
    }

    /** A vanilla menu type the guest's client builds itself from {@code type}. */
    private void open(InventoryMenu opened, int type, String title, int size) {
        GuestMenus.open(this, opened, type, title, size);
    }

    /** A menu a mod opened for this guest: the guest's client opened its own copy; it learns the id. */
    public void adopt(InventoryMenu opened) {
        GuestMenus.adopt(this, opened);
    }

    public int nextWindowId() {
        windowId = windowId % 100 + 1;
        return windowId;
    }

    /** Becomes a listener of the menu and sends its whole content, as the original server does. */
    public void listen(InventoryMenu opened) {
        GuestMenus.listen(this, opened);
    }

    public void sendContent(InventoryMenu opened) {
        GuestMenus.sendContent(this, opened);
    }

    @Override
    public void onSlotChanged(InventoryMenu changed, int slot, ItemStack stack) {
        MenuUpdates.slot(this, changed, slot, stack);
    }

    @Override
    public void onDataChanged(InventoryMenu changed, int id, int value) {
        guest.send(MenuData.of(changed.networkId, id, value));
    }
}
