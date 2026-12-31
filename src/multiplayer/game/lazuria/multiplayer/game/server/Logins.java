package lazuria.multiplayer.game.server;

import lazuria.launch.LoginFeatures;
import lazuria.mods.wideids.WideWire;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestBody;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.guest.KeptBag;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.LoginWorld;
import lazuria.multiplayer.rules.QuitLine;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.GameEventPacket;
import net.minecraft.network.packet.LoginPacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.PlayerMovePacket;
import net.minecraft.network.packet.PlayerRespawnPacket;
import net.minecraft.network.packet.SpawnPointPacket;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/**
 * Joining, respawning and leaving, in the order the original server sends things (rule
 * {@code login.order}).
 */
public final class Logins {
    private final Host host;
    /** A guest's death whose mod hook throws: completed, logged once per origin. */
    public final lazuria.multiplayer.rules.DeathFaults deaths;

    Logins(Host host) {
        this.host = host;
        this.deaths = new lazuria.multiplayer.rules.DeathFaults(host::log);
    }

    public void login(Guest g, LoginPacket packet) {
        if (packet.gameVersion != 14) {
            g.kick(packet.gameVersion > 14 ? "Outdated server!" : "Outdated client!");
            return;
        }
        g.name = packet.username;
        g.features = packet.seed;
        g.vanilla = host.settings.vanilla && !g.sync();
        String refusal = refusal(g);
        if (refusal != null) {
            g.kick(refusal);
            return;
        }
        if (host.accounts != null) {
            host.accounts.begin(g, new LoginPacket("", 1));
            return;
        }
        enter(g);
    }

    void enter(Guest g) {
        for (Guest other : host.playing()) {
            if (other.name.equalsIgnoreCase(g.name)) {
                if (host.accounts != null) {
                    g.kick("A conta ja esta conectada.");
                    return;
                }
                other.kick("You logged in from another location");
            }
        }
        GuestPlayer player = GuestBody.create(host.mc, host.world, g);
        NbtCompound saved = host.files.load(g.name);
        lazuria.multiplayer.game.guest.GuestStats.begins(g, saved);
        if (saved != null) {
            player.readNbt(saved);
            KeptBag.read(g, saved);
        } else {
            placeAtSpawn(player);
        }
        World world = dimension(player);
        g.player = player;
        LoginPacket response = new LoginPacket("", player.networkId);
        response.seed = world.getSeed();
        response.dimension = (byte) world.dimension.id;
        g.send(response);
        g.send(WorldSpawn.at(new SpawnPointPacket(), world));
        if (g.wide()) {
            g.send((Packet) WideWire.hello());
        }
        if (g.sync()) g.send(SyncPacket.hello(host.registry));
        sendWorldState(g, world);
        host.console.broadcast("§e" + g.name + " joined the game.", false, g);
        world.addEntity(player);
        g.view.join();
        g.place();
        g.sendTime(world.getTime());
        KeptBag.begins(player);
        if (g.sync()) Payloads.joined(g);
        if (host.plugins.active()) host.plugins.joined(g.name);
        host.log(g.login.id() + " logged in with entity id " + player.networkId + " at ("
                + player.x + ", " + EntityViews.feet(player) + ", " + player.z + ")");
    }

    /**
     * The answer to a launch's plan query (docs/resolver/same-mod.md, "The same mod"): the plan's lines naming the copy
     * of each mod in several ecosystems this host runs, under {@code lazuria-plan}, before any online check.
     */
    public static boolean answeredPlan(Guest g, LoginPacket packet) {
        if (!LoginFeatures.asked(packet.seed, LoginFeatures.PLAN_QUERY)) {
            return false;
        }
        g.end(OnlineMode.planAnswer());
        return true;
    }

    String refusal(Guest g) {
        if (!g.name.matches("[A-Za-z0-9_]{1,16}")) {
            return "Invalid username!";
        }
        if (!host.settings.vanilla && !g.sync()) {
            return "This world is hosted by the lazuria-loader: join with the lazuria-loader and host.join=on";
        }
        if (WideWire.enabled() && !g.wide()) {
            return "This host uses block ids above 255: join with the lazuria-loader and ids.extend=on";
        }
        String listed = host.lists.refusal(g.name, g.address);
        if (listed != null) {
            return listed;
        }
        return host.playing().size() >= host.settings.maxPlayers ? "The server is full!" : null;
    }

    /** The time and rain of the world the guest logs in to, as the official server sends its player's world's. */
    private void sendWorldState(Guest g, World world) {
        g.sendTime(world.getTime());
        if (world.isRaining()) {
            GameEventPacket rain = new GameEventPacket();
            rain.event = 1;
            g.send(rain);
        }
    }

    /** The world of the dimension the player was saved in; the home world when the game has no such dimension. */
    private World dimension(GuestPlayer player) {
        World world = LoginWorld.of(player.dimension, host.world.dimension.id, host.world,
                d -> host.realms.world(d, null), host.settings.allowNether);
        if (world == host.world && player.dimension != world.dimension.id) {
            host.log(player.name + " was saved in dimension " + player.dimension + ", which this host does not have");
            world = host.world;
            player.dimension = world.dimension.id;
            placeAtSpawn(player);
        }
        player.world = world;
        return world;
    }

    /**
     * The official server's new player: near the world spawn, up to 10 blocks off on each axis, on the
     * top solid block of a column that keeps the spawn's z (the official server picks the column's z
     * before it moves z, a quirk kept), then raised while it would stand in a block. Its feet are a
     * player's eye height above that block, as the official server places them (it sets the place
     * before it zeroes the player's eye offset), so a new player appears in the air and lands; its
     * first collision check still sees its box on the block.
     */
    private void placeAtSpawn(GuestPlayer player) {
        World world = host.world;
        Vec3i spawn = world.getSpawnPoint();
        int x = spawn.x;
        int y = spawn.y;
        int z = spawn.z;
        if (!world.dimension.noSky) {
            x += player.random.nextInt(20) - 10;
            y = topSolid(world, x, z);
            z += player.random.nextInt(20) - 10;
        }
        // the official check still sees the player's box on the block, where it stood before the lift
        player.setPositionAndAngles(x + 0.5, y, z + 0.5, 0.0f, 0.0f);
        double feet = (double) y + GuestPlayer.SERVER_EYE_HEIGHT;
        boolean blocked = !world.getCollisions(player, player.shape).isEmpty();
        player.setPositionAndAngles(x + 0.5, feet, z + 0.5, 0.0f, 0.0f);
        while (blocked && feet < 127) {
            player.setPositionAndAngles(x + 0.5, ++feet, z + 0.5, 0.0f, 0.0f);
            blocked = !world.getCollisions(player, player.shape).isEmpty();
        }
    }

    /** The official server's top solid block: above the highest block that blocks movement (not water). */
    private static int topSolid(World world, int x, int z) {
        for (int y = 127; y > 0; y--) {
            int id = world.getBlock(x, y, z);
            if (id != 0 && net.minecraft.block.Block.BY_ID[id] != null
                    && net.minecraft.block.Block.BY_ID[id].material.blocksMovement()) {
                return y + 1;
            }
        }
        return -1;
    }

    /** The original server's position packet: its y field carries the eye, its stance the player's y (the feet). */
    public static PlayerMovePacket position(GuestPlayer p) {
        return new net.minecraft.network.packet.PlayerMovePacket__PositionAndAngles(p.x,
                p.y + GuestPlayer.SERVER_EYE_HEIGHT, p.y, p.z, p.yaw, p.pitch, false);
    }

    /**
     * The official server's respawn: in the home dimension, at the player's bed when it is still
     * there (else "bed not valid" and the world spawn), with the bed kept for the next death.
     */
    public void respawn(Guest g) {
        GuestPlayer old = g.player;
        Realms.Realm left = host.realms.of(old.world);
        if (left != null) {
            left.entities.unwatchAll(g);
            left.entities.remove(old);
        }
        g.view.leave();
        DimensionTravel.leave(host, old, old.world);
        if (!old.removed) { // a respawn before the dead body went: the mods' code for that runs now, as in single player
            old.remove();
        }
        if (Payloads.mods125()) {
            lazuria.core.Hooks.fire("hosting.player-left", old);
        }
        GuestPlayer player = GuestBody.create(host.mc, host.world, g);
        // the official server's respawned player keeps the entity id, which the guest's client keeps too
        player.networkId = old.networkId;
        placeAtSpawn(player);
        Vec3i bed = old.getSpawnPoint();
        if (bed != null) {
            Vec3i valid = net.minecraft.entity.mob.player.PlayerEntity.loadSpawnPoint(host.world, bed);
            if (valid != null) {
                player.setPositionAndAngles(valid.x + 0.5f, valid.y + 0.1f, valid.z + 0.5f, 0.0f, 0.0f);
                player.setSpawnPoint(bed);
            } else {
                GameEventPacket notValid = new GameEventPacket();
                notValid.event = 0;
                g.send(notValid);
            }
        }
        g.forgetMenu();
        g.player = player;
        g.lastHealth = Integer.MIN_VALUE;
        g.send(new PlayerRespawnPacket((byte) host.world.dimension.id));
        g.place();
        sendWorldState(g, host.world);
        g.view.join();
        host.world.addEntity(player);
        KeptBag.begins(player);
    }

    /**
     * A guest that sent its quit leaves once the packets already read this tick ran: the official
     * server announces it to every player, the leaving one too, then logs the player out (rule guests.quit).
     */
    public void quit(Guest g) {
        if (g.quitting) {
            left(g, g.leaveReason);
        }
    }

    /**
     * The quitting guests close in the next tick's network work, as the official server drops a closed
     * connection there: until then the trackers and the world's tick still write to them.
     */
    void closeQuits(java.util.List<Guest> guests) {
        for (Guest g : guests) {
            if (g.quitting && !g.gone) {
                // the official world never drops a dead player that rides a live vehicle, nor one that left dead: it keeps
                // watching what it watched and its connection is still written to (rule guests.quit)
                boolean rides = g.player != null && (g.player.vehicle != null && !g.player.vehicle.removed || g.player.health <= 0);
                if (g.player != null && !rides) {
                    g.realm().entities.forget(g);
                }
                g.gone = true;
                g.closed = !rides;
                g.ghost = rides;
                g.connection.close("disconnect.quitting", new Object[0]);
            }
        }
    }

    /** Every playing guest's file. */
    void savePlayers() {
        for (Guest g : host.playing()) {
            host.files.save(g.player);
        }
    }

    /**
     * A dedicated host stops: every guest's screen closes as the guest's leaving closes it, and its file is saved (rule
     * {@code dedicated.stop-puts-down}). What it has on its cursor or in a crafting grid is in no file: the official
     * server's stop loses it, where single player closes the screen as its world does. It falls to the ground, which is
     * saved after.
     */
    void putDown() {
        for (Guest g : host.playing()) {
            GuestPlayer p = g.player;
            if (p.menu != p.playerMenu) {
                host.as(p, p::closeMenu);
            }
            lazuria.multiplayer.game.menus.HostScreens.closed(g);
            host.files.save(p);
            host.as(p, () -> lazuria.multiplayer.game.menus.MenuUpdates.close(p)); // its own inventory's, as it leaves the world
        }
    }

    public void left(Guest g, String reason) {
        if (g.player == null && !g.closed && !g.loggedOut) {
            // the official login handler logs a connection that ended while it waited, without the reason (rule login.log)
            host.log(g.login.lost());
            g.loggedOut = true;
        }
        if (g.player == null || g.loggedOut) {
            return;
        }
        // the official server logs a quit or a lost connection but not a kick (rule guests.quit-line), tells every
        // player, then logs the player out, which takes it off the players a broadcast reaches (rule guests.quit)
        String line = QuitLine.of(g.name, reason, g.closed);
        if (line != null) {
            host.log(line);
        }
        host.console.broadcast("§e" + g.name + " left the game.", false);
        g.loggedOut = true;
        if (g.sync()) Payloads.left(g, reason);
        if (host.plugins.active()) host.plugins.left(g.name);
        GuestPlayer p = g.player;
        if (p.menu != p.playerMenu) {
            host.as(p, p::closeMenu);
        }
        lazuria.multiplayer.game.menus.HostScreens.closed(g); // one with no menu of its own too
        host.files.save(p);
        p.world.removeEntity(p);
        host.files.left(p);
        if (!g.quitting) {
            g.realm().entities.forget(g);
        }
        g.view.leave();
    }
}
