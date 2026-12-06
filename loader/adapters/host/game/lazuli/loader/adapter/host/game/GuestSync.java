package lazuli.loader.adapter.host.game;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.spi.Severity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.PacketHandler;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.storage.AlphaWorldStorage;
import net.minecraft.world.storage.EmptyWorldStorage;

/** A guest's side of the host side channel: applies what the host sends, declares its open menu. */
final class GuestSync {
    static HostSettings settings;
    static Minecraft minecraft;
    private static boolean joined;
    private static InventoryMenu declared;

    private GuestSync() {
    }

    static void received(PacketHandler handler, int kind, DataInputStream in) throws IOException {
        ClientNetworkHandler client = (ClientNetworkHandler) handler;
        MultiplayerWorld world = (MultiplayerWorld) minecraft.world;
        switch (kind) {
            case SyncPacket.HELLO:
                hello(client, in);
                return;
            case SyncPacket.BLOCK_ENTITY:
                blockEntity(world, in.readInt(), in.readShort(), in.readInt(), SyncPacket.readNbt(in));
                return;
            case SyncPacket.SPAWN:
                spawn(world, in.readInt(), SyncPacket.readNbt(in));
                return;
            case SyncPacket.MENU:
                menu(world, in.readInt(), in.readUTF(), new int[] {in.readInt(), in.readInt(), in.readInt()});
                return;
            default:
                settings.diagnostics.log(Severity.WARNING, "host side channel kind " + kind + " ignored");
        }
    }

    private static void hello(ClientNetworkHandler client, DataInputStream in) throws IOException {
        in.readInt();
        String host = SyncPacket.readLong(in);
        List<String> differences = Registry.differences(host, Registry.snapshot(), 8);
        if (differences.isEmpty()) {
            joined = true;
            declared = null;
            settings.diagnostics.log(Severity.INFO, "joined a host with the same id tables");
            return;
        }
        for (String line : differences) {
            settings.diagnostics.log(Severity.ERROR, "id table: " + line);
        }
        client.disconnect();
        client.onDisconnect("disconnect.genericReason", new Object[] {"This host's mods differ from yours: "
                + differences.get(0)});
    }

    /** Into the block entity the block at that place has (the world creates it); none, nothing to do. */
    private static void blockEntity(MultiplayerWorld world, int x, int y, int z, NbtCompound nbt) {
        BlockEntity existing = world.getBlockEntity(x, y, z);
        if (existing != null) {
            existing.readNbt(nbt);
        }
    }

    /** An entity the original protocol cannot spawn: built from its own save data, as a mob packet builds one. */
    private static void spawn(MultiplayerWorld world, int id, NbtCompound nbt) {
        Entity entity = Entities.create(nbt, world);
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
    private static void menu(MultiplayerWorld world, int windowId, String menuClass, int[] use) {
        if (minecraft.player == null) {
            return;
        }
        InventoryMenu open = minecraft.player.menu;
        if (!open.getClass().getName().equals(menuClass) && use[1] >= 0) {
            replay(world, use);
            open = minecraft.player.menu;
        }
        if (open.getClass().getName().equals(menuClass)) {
            open.networkId = windowId;
            return;
        }
        settings.diagnostics.log(Severity.WARNING, "host opened " + menuClass + " but this client has "
                + (open == null ? "none" : open.getClass().getName()));
    }

    /**
     * A world joined over the network gets single-player storage of its own, in
     * {@code saves/lazuli-guest-<seed>}: mods written for single player keep per-world files there
     * (and fail on the network world's empty storage). Nothing of it reaches the host.
     */
    static void worldSet(Minecraft mc, net.minecraft.world.World world) {
        if (world instanceof MultiplayerWorld && Access.world_storage(world) instanceof EmptyWorldStorage) {
            java.io.File saves = new java.io.File(settings.gameDir.toFile(), "saves");
            Access.world_storage_set(world, new AlphaWorldStorage(saves, "lazuli-guest-" + world.getSeed(), false));
        }
    }

    private static void replay(MultiplayerWorld world, int[] use) {
        int id = world.getBlock(use[0], use[1], use[2]);
        net.minecraft.block.Block block = id > 0 && id < net.minecraft.block.Block.BY_ID.length
                ? net.minecraft.block.Block.BY_ID[id] : null;
        if (block == null) {
            return;
        }
        world.isMultiplayer = false;
        try {
            block.use(world, use[0], use[1], use[2], minecraft.player);
        } finally {
            world.isMultiplayer = true;
        }
    }

    /**
     * On a joined host, other players are of this client's own player class, as every player is in
     * single player, where the mods were written: a mod that casts any player to it keeps working.
     */
    static boolean addPlayer(net.minecraft.network.packet.AddPlayerPacket packet) {
        if (!joined || !(minecraft.world instanceof MultiplayerWorld)) {
            return false;
        }
        RemotePlayer player = new RemotePlayer(minecraft, minecraft.world, packet.name);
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

    /** Each tick: tells the host which menu this client has open, when it changed. */
    static void tick(Minecraft mc) {
        if (!joined || !(mc.world instanceof MultiplayerWorld) || mc.player == null) {
            joined &= mc.world instanceof MultiplayerWorld;
            return;
        }
        InventoryMenu open = mc.player.menu;
        if (open != declared) {
            declared = open;
            mc.getNetworkHandler().sendPacket(SyncPacket.declare(open.networkId, open.getClass().getName(),
                    open.slots.size()));
        }
    }
}
