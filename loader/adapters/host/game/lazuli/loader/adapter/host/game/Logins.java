package lazuli.loader.adapter.host.game;

import lazuli.loader.adapter.wideids.WideWire;
import lazuli.loader.core.net.LoginFeatures;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.GameEventPacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerRespawnPacket;
import net.minecraft.network.packet.SpawnPointPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/** Joining, respawning and leaving, in the order the original server sends things. */
final class Logins {
    private final Host host;

    Logins(Host host) {
        this.host = host;
    }

    void login(Guest g, LoginPacket packet) {
        if (packet.gameVersion != 14) {
            g.kick(packet.gameVersion > 14 ? "Outdated server!" : "Outdated client!");
            return;
        }
        g.name = packet.username;
        g.features = packet.seed;
        String refusal = refusal(g);
        if (refusal != null) {
            g.kick(refusal);
            return;
        }
        for (Guest other : host.playing()) {
            if (other.name.equalsIgnoreCase(g.name)) {
                other.kick("You logged in from another location");
            }
        }
        World world = host.world;
        GuestPlayer player = new GuestPlayer(host.mc, world, g);
        NbtCompound saved = host.files.load(g.name);
        if (saved != null) {
            player.readNbt(saved);
        } else {
            placeAtSpawn(player);
        }
        g.player = player;
        LoginPacket response = new LoginPacket("", player.networkId);
        response.seed = world.getSeed();
        response.dimension = (byte) world.dimension.id;
        g.send(response);
        Vec3i spawn = world.getSpawnPoint();
        SpawnPointPacket point = new SpawnPointPacket();
        point.x = spawn.x;
        point.y = spawn.y;
        point.z = spawn.z;
        g.send(point);
        if (g.wide()) {
            g.send((Packet) WideWire.hello());
        }
        g.send(SyncPacket.hello(host.registry));
        sendWorldState(g);
        world.addEntity(player);
        g.placeWhenFilled();
        g.view.tick(host.settings.chunksPerTick);
        player.listen(player.playerMenu);
        host.log(g.name + " [/" + g.address + "] logged in with entity id " + player.networkId + " at ("
                + player.x + ", " + EntityViews.feet(player) + ", " + player.z + ")");
        host.console.broadcast("§e" + g.name + " joined the game.");
    }

    private String refusal(Guest g) {
        if (!g.name.matches("[A-Za-z0-9_]{1,16}")) {
            return "Invalid username!";
        }
        if (!LoginFeatures.asked(g.features, LoginFeatures.HOST_SYNC)) {
            return "This world is hosted by the lazuli-loader: join with the lazuli-loader and host.join=on";
        }
        if (WideWire.enabled() && !g.wide()) {
            return "This host uses block ids above 255: join with the lazuli-loader and ids.extend=on";
        }
        String listed = host.lists.refusal(g.name, g.address);
        if (listed != null) {
            return listed;
        }
        return host.playing().size() >= host.settings.maxPlayers ? "The server is full!" : null;
    }

    private void sendWorldState(Guest g) {
        WorldTimePacket time = new WorldTimePacket();
        time.time = host.world.getTime();
        g.send(time);
        if (host.world.isRaining()) {
            GameEventPacket rain = new GameEventPacket();
            rain.event = 1;
            g.send(rain);
        }
    }

    /** The world spawn, raised to the first two air blocks; the original server uses its spawn fuzz. */
    private void placeAtSpawn(GuestPlayer player) {
        Vec3i spawn = host.world.getSpawnPoint();
        int y = Math.max(1, host.world.getHeight(spawn.x, spawn.z));
        while (y < 126 && (host.world.getBlock(spawn.x, y, spawn.z) != 0 || host.world.getBlock(spawn.x, y + 1, spawn.z) != 0)) {
            y++;
        }
        player.setPositionAndAngles(spawn.x + 0.5, y, spawn.z + 0.5, 0.0f, 0.0f);
    }

    /** The original server's position packet: its y field carries the eye, its stance the feet. */
    static PlayerMovePacket position(GuestPlayer p) {
        return new net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles(p.x, p.y, EntityViews.feet(p), p.z,
                p.yaw, p.pitch, false);
    }

    void respawn(Guest g) {
        GuestPlayer old = g.player;
        host.world.removeEntity(old);
        GuestPlayer player = new GuestPlayer(host.mc, host.world, g);
        placeAtSpawn(player);
        g.player = player;
        g.lastHealth = Integer.MIN_VALUE;
        g.send(new PlayerRespawnPacket((byte) host.world.dimension.id));
        host.world.addEntity(player);
        g.placeWhenFilled();
        player.listen(player.playerMenu);
    }

    void left(Guest g, String reason) {
        if (g.player == null) {
            return;
        }
        GuestPlayer p = g.player;
        if (p.menu != p.playerMenu) {
            host.as(p, p::closeMenu);
        }
        host.files.save(p);
        host.world.removeEntity(p);
        host.entities.forget(g);
        host.log(g.name + " lost connection: " + reason);
        host.console.broadcast("§e" + g.name + " left the game.");
    }
}
