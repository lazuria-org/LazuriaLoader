package lazuria.multiplayer.game.joined;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;
import lazuria.api.Severity;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.menus.HostScreens;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.entities.EntityFields;
import lazuria.multiplayer.game.entities.SpawnPackets;
import lazuria.multiplayer.game.guest.Use;
import lazuria.multiplayer.game.menus.ForgeMenus;
import lazuria.multiplayer.game.menus.MenuData;
import lazuria.multiplayer.game.menus.StackData;
import lazuria.multiplayer.game.server.HostSettings;
import lazuria.multiplayer.game.server.Registry;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.game.world.BlockEntityFields;
import lazuria.multiplayer.game.world.BlockStates;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketHandler;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.storage.AlphaWorldStorage;
import net.minecraft.world.storage.EmptyWorldStorage;

/** A guest's side of the host side channel: applies what the host sends, declares its open menu. */
public final class GuestSync {
    public static HostSettings settings;
    public static Minecraft minecraft;
    private static boolean joined;
    private static InventoryMenu declared;

    private GuestSync() {
    }

    /** This client is in a host's world and has its side channel. */
    public static boolean joined() {
        return joined;
    }

    public static void received(PacketHandler handler, int kind, DataInputStream in) throws IOException {
        ClientNetworkHandler client = (ClientNetworkHandler) handler;
        MultiplayerWorld world = (MultiplayerWorld) minecraft.world;
        switch (kind) {
            case SyncPacket.HELLO:
                hello(client, in);
                return;
            case SyncPacket.BLOCK_ENTITY:
                blockEntity(world, HostWire.readPlace(in), SyncPacket.readNbt(in));
                return;
            case SyncPacket.SPAWN:
                spawn(world, in.readInt(), SyncPacket.readNbt(in));
                return;
            case SyncPacket.ENTITY_FIELDS:
                EntityFields.received(world, in);
                return;
            case SyncPacket.MENU:
                menu(world, new HostWire.Menu(in));
                return;
            case SyncPacket.SOUND:
                GuestWorld.sound(world, in);
                return;
            case SyncPacket.REDRAW:
                GuestWorld.redraw(world, in);
                return;
            case SyncPacket.FIELDS:
                BlockEntityFields.apply(world, in);
                return;
            case SyncPacket.STATES:
                BlockStates.received(world, in);
                return;
            case SyncPacket.MENU_DATA:
                MenuData.received(minecraft.player, in);
                return;
            case SyncPacket.STACK_DATA:
                StackData.received(minecraft.player, in);
                return;
            case SyncPacket.PAYLOAD:
                Payloads.fromHost(in);
                    return;
            default:
                settings.diagnostics.log(Severity.WARNING, "host side channel kind " + kind + " ignored");
        }
    }

    private static void hello(ClientNetworkHandler client, DataInputStream in) throws IOException {
        String host = HostWire.readHello(in);
        // an adapter that numbers entries itself takes the host's numbers first (StationAPI's registries)
        Object refused = EarlyStacks.kept(client, () -> lazuria.core.Hooks.fire(Registry.HOST_IDS, host,
                GuestSync.class.getClassLoader(), client).result());
        List<String> differences = HostPlans.leaveReasons(host, refused);
        if (differences.isEmpty()) {
            joined = true;
            declared = null;
            settings.diagnostics.log(Severity.INFO, "joined a host with the same id tables");
            Payloads.joined(client);
            return;
        }
        for (String line : differences) {
            settings.diagnostics.log(Severity.ERROR, "id table: " + line);
        }
        client.disconnect();
        HostPlans.leave(differences.get(0));
    }

    /**
     * Into the block entity the block at that place has (the world creates it). A single-player
     * mod's block may create its block entity only outside a network world; then the host's save
     * data builds it here, as a world load would, so its menu and renderer have it. A block entity of
     * another kind than the host's (built while this client showed another block there) is replaced
     * by the host's.
     */
    private static void blockEntity(MultiplayerWorld world, int[] at, NbtCompound nbt) {
        int x = at[0];
        int y = at[1];
        int z = at[2];
        if (nbt.getValues().isEmpty()) {
            GuestWorld.vacated(world, x, y, z);
            return;
        }
        BlockEntity existing = world.getBlockEntity(x, y, z);
        if (existing != null && GuestWorld.sameKind(existing, nbt) && !GuestWorld.rebuilds(minecraft.player, existing)) {
            StandingData.read(existing, nbt);
            return;
        }
        if (existing != null) {
            GuestWorld.retired(existing, () -> world.removeBlockEntity(x, y, z));
        }
        int id = world.getBlock(x, y, z);
        if (id > 0 && id < net.minecraft.block.Block.HAS_BLOCK_ENTITY.length
                && net.minecraft.block.Block.HAS_BLOCK_ENTITY[id]) {
            BlockEntity built = BlockEntity.fromNbt(nbt);
            if (built != null) {
                world.setBlockEntity(x, y, z, built);
                if (existing != null) {
                    Followers.follow(world, existing, built);
                }
            }
        }
    }

    /** An entity the original protocol cannot spawn: built from its own save data, as a mob packet builds one. */
    private static void spawn(MultiplayerWorld world, int id, NbtCompound nbt) {
        Entity entity = nbt.contains(SpawnPackets.CLASS) ? SpawnPackets.unregistered(world, nbt)
                : Entities.create(nbt, world);
        if (entity == null) {
            settings.diagnostics.log(Severity.WARNING, "host spawned an unknown entity " + nbt.getString("id"));
            return;
        }
        entity.networkId = id;
        entity.lastKnownX = MathHelper.floor(entity.x * 32.0);
        entity.lastKnownY = MathHelper.floor(entity.y * 32.0);
        entity.lastKnownZ = MathHelper.floor(entity.z * 32.0);
        if (entity instanceof MobEntity) {
            ((MobEntity) entity).interpolateOnly = true;
        }
        world.forceEntity(id, entity);
    }

    /**
     * A menu a mod opened on the host for this guest. The guest's client usually opened its own copy
     * with the same action; a mod that opens menus only in single player (it leaves them to a server
     * in a network world) gets that action replayed here as in single player, so its own screen opens.
     */
    private static void menu(MultiplayerWorld world, HostWire.Menu message) {
        int windowId = message.windowId;
        String menuClass = message.menuClass;
        int[] use = message.use;
        if (minecraft.player == null) {
            return;
        }
        if (windowId == lazuria.multiplayer.game.menus.HostScreens.NO_MENU) { // a mod's screen that has no menu
            if (minecraft.screen == null || !minecraft.screen.getClass().getName().equals(menuClass)) {
                replay(world, use);
            }
            return;
        }
        ForgeMenus.openForgeMenu(minecraft.player.menu, menuClass, message.forgeMod, message.forge);
        InventoryMenu open = minecraft.player.menu;
        if (!open.getClass().getName().equals(menuClass) && use[0] != Use.NONE_KIND) {
            replay(world, use);
            open = minecraft.player.menu;
        }
        if (open.getClass().getName().equals(menuClass)) {
            open.networkId = windowId;
            settings.diagnostics.log(Severity.INFO, "host menu " + menuClass + " window " + windowId + " (use kind "
                    + use[0] + ")");
            return;
        }
        String at = "";
        if (use[0] == Use.BLOCK) {
            BlockEntity be = world.getBlockEntity(use[1], use[2], use[3]);
            at = " (block " + world.getBlock(use[1], use[2], use[3]) + " at " + use[1] + " " + use[2] + " " + use[3]
                    + ", block entity " + (be == null ? "none" : be.getClass().getName()) + ")";
        }
        settings.diagnostics.log(Severity.WARNING, "host opened " + menuClass + " but this client has "
                + (open == null ? "none" : open.getClass().getName()) + at);
    }

    /**
     * A world joined over the network gets single-player storage of its own, in
     * {@code saves/lazuria-guest-<seed>}: mods written for single player keep per-world files there
     * (and fail on the network world's empty storage). Nothing of it reaches the host. True (refused)
     * when a mod's own dimension travel would switch a joined client to a single-player world it
     * built: travel is the host's, which moves this player and sends it the new world.
     */
    public static boolean worldSet(Minecraft mc, net.minecraft.world.World world) {
        if (joined && mc.world instanceof MultiplayerWorld && world != null && !(world instanceof MultiplayerWorld)) {
            settings.diagnostics.log(Severity.INFO, "kept the host's world: a mod switched to its own "
                    + world.dimension.id + " world");
            return true;
        }
        if (world instanceof MultiplayerWorld && Access.world_storage(world) instanceof EmptyWorldStorage) {
            java.io.File saves = new java.io.File(settings.gameDir.toFile(), "saves");
            Access.world_storage_set(world, new AlphaWorldStorage(saves, "lazuria-guest-" + world.getSeed(), false));
        }
        return false;
    }

    /**
     * A slot packet on a joined client. A mod's menu this client opened
     * on its own is window 0 until the host names it, the window the player's own slots use: a packet
     * for window 0 then goes to the player's own menu, as the client of later versions does, never into
     * the mod's menu, which may have none of those slots. A slot past the open menu's list is dropped.
     */
    public static boolean slot(net.minecraft.network.packet.InventoryMenuSlotContentPacket packet) {
        if (!joined || minecraft.player == null || packet.menuId < 0) {
            return false;
        }
        InventoryMenu open = minecraft.player.menu;
        InventoryMenu own = minecraft.player.playerMenu;
        if (packet.menuId == 0 && open != own && open.networkId == 0) {
            if (packet.slot >= 0 && packet.slot < own.slots.size()) {
                own.setItem(packet.slot, packet.item);
            }
            return true;
        }
        return packet.menuId == open.networkId && (packet.slot < 0 || packet.slot >= open.slots.size());
    }

    /** The action that opened the host's menu, run here as single player runs it: a block, an item or an entity. */
    private static void replay(MultiplayerWorld world, int[] use) {
        net.minecraft.client.entity.mob.player.ClientPlayerEntity player = minecraft.player;
        world.isMultiplayer = false;
        GuestWorld.predicting(true); // as the local player's own use: what it changes is predicted
        lazuria.multiplayer.modcode.NetworkWorldTest.replaying = true; // a mod's "network world?" test answers no
        try {
            if (use[0] == Use.BLOCK) {
                int id = world.getBlock(use[1], use[2], use[3]);
                if (id > 0 && id < net.minecraft.block.Block.BY_ID.length && net.minecraft.block.Block.BY_ID[id] != null) {
                    net.minecraft.block.Block.BY_ID[id].use(world, use[1], use[2], use[3], player);
                }
            } else if (use[0] == Use.ITEM && use[1] >= 0 && use[1] < player.inventory.items.length) {
                net.minecraft.item.ItemStack stack = player.inventory.items[use[1]];
                if (stack != null) {
                    stack.startUsing(world, player);
                }
            } else if (use[0] == Use.ENTITY) {
                Entity entity = world.getEntity(use[1]);
                if (entity != null) {
                    entity.interact(player);
                }
            }
        } finally {
            world.isMultiplayer = true;
            GuestWorld.predicting(false);
            lazuria.multiplayer.modcode.NetworkWorldTest.replaying = false;
        }
    }

    /**
     * On a joined host, other players are of this client's own player class, as every player is in
     * single player, where the mods were written: a mod that casts any player to it keeps working.
     */
    public static boolean addPlayer(net.minecraft.network.packet.AddPlayerPacket packet) {
        if (!joined || !(minecraft.world instanceof MultiplayerWorld)) {
            return false;
        }
        // building a player of the client's own class may point the camera at it (mods do): keep the camera
        net.minecraft.entity.mob.MobEntity camera = minecraft.camera;
        RemotePlayer player = new RemotePlayer(minecraft, minecraft.world, packet.name);
        minecraft.camera = camera;
        player.lastKnownX = packet.x;
        player.lastKnownY = packet.y;
        player.lastKnownZ = packet.z;
        player.prevX = player.lastX = packet.x / 32.0;
        player.prevY = player.lastY = packet.y / 32.0;
        player.prevZ = player.lastZ = packet.z / 32.0;
        player.setEquipment(0, packet.itemInHand == 0 ? -1 : packet.itemInHand, 0);
        player.updatePositionAndAngles(packet.x / 32.0, packet.y / 32.0, packet.z / 32.0, packet.yaw * 360 / 256.0f,
                packet.pitch * 360 / 256.0f);
        ((MultiplayerWorld) minecraft.world).forceEntity(packet.id, player);
        return true;
    }

    /**
     * Each tick: drops the items this client's own world code put down (a single-player mod's block
     * entity ticking here, a pipe dropping what it carries), since items are the host's: the host
     * sends every item there is. Then tells the host which menu this client has open, when it changed.
     */
    public static void tick(Minecraft mc) {
        HostPlans.left(mc);
        if (!joined || !(mc.world instanceof MultiplayerWorld) || mc.player == null) {
            Payloads.stillJoined(joined &= mc.world instanceof MultiplayerWorld);
            ScreenLines.clear();
            return;
        }
        MultiplayerWorld world = (MultiplayerWorld) mc.world;
        GuestDeath.tick(mc); // before the sweep below: the items its death code drops leave this tick
        for (Object o : ((java.util.List<?>) world.entities).toArray()) {
            Entity e = (Entity) o;
            if (e instanceof ItemEntity && world.getEntity(e.networkId) != e) {
                world.removeEntity(e);
            }
        }
        HostScreens.tellHeldKeys(mc);
        ScreenLines.tick(mc);
        FirstFrames.ready(mc);
        OldSelves.leave(mc);
        InventoryMenu open = mc.player.menu;
        if (open != declared) {
            declared = open;
            mc.getNetworkHandler().sendPacket(SyncPacket.declare(open.networkId, open.getClass().getName(),
                    open.slots.size()));
        }
    }
}
