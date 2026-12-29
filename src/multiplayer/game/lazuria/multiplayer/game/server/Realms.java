package lazuria.multiplayer.game.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.world.BlockEntityFields;
import lazuria.multiplayer.game.world.ChunkResidency;
import lazuria.multiplayer.game.world.Weather;
import lazuria.multiplayer.game.world.WorldChanges;
import net.minecraft.network.packet.PlayerRespawnPacket;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;

/**
 * The host's worlds, one per dimension, as the official server keeps one per dimension. The game
 * ticks one of them, the world of the host's own player ({@link #game}); the host ticks every other
 * world a guest is in, with the player context on a guest who is there. A guest who changes
 * dimension (a nether portal, or a mod's own travel, both of which build a world and hand it to the
 * game) gets that dimension's world and the respawn packet, the new chunks and its place. When the
 * host's own player changes dimension, the game moves to the host's world of that dimension and the
 * world it left stays with the guests in it. The home world (the one the host opened) is kept; another
 * world nobody has been in for 30 s is saved and dropped. A world with nobody in it is not ticked:
 * single player drops the world its player leaves, so nothing there moves until someone comes back.
 */
public final class Realms {
    /** One dimension's world with its block and entity sync. */
    public static final class Realm {
        /** Its spawn as its guests were last told ({@link WorldSpawn}). */
        net.minecraft.util.math.Vec3i spawn;
        public final World world;
        public final EntityViews entities;
        public final WorldChanges changes;
        public final BlockEntityFields fields;
        long emptySince = -1;

        /** In what order this world writes its chunks. */
        final lazuria.multiplayer.game.world.SaveOrder saves = new lazuria.multiplayer.game.world.SaveOrder();

        Realm(Host host, World world) {
            this.world = world;
            this.entities = new EntityViews(host, world);
            this.changes = new WorldChanges(host, world, entities);
            this.fields = host.settings.mirrorFields ? new BlockEntityFields(host.settings, changes) : null;
        }
    }

    private final Host host;
    public final Realm home;
    /** The world the game itself ticks: the host's own player's. */
    Realm game;
    private final Map<Integer, Realm> others = new LinkedHashMap<>();

    Realms(Host host) {
        this.host = host;
        if (host.settings.hosting()) {
            host.log("block metadata changes reach guests for " + SideSplit.markModBlocks() + " mod block ids");
        }
        this.home = new Realm(host, host.world);
        this.game = home;
        host.world.addEventListener(home.changes);
        if (keepsNether()) {
            // the official server opens its Nether with the overworld and prepares its start region (rule dimensions.nether-start)
            World nether = world(-1, null);
            if (nether != null) {
                host.log("Preparing start region for level 1");
                Vec3i spawn = nether.getSpawnPoint();
                for (int k = -196; k <= 196; k += 16) {
                    for (int l = -196; l <= 196; l += 16) {
                        ChunkResidency.load(nether, spawn.x + k >> 4, spawn.z + l >> 4);
                        while (nether.doLightUpdates()) {
                            continue;
                        }
                    }
                }
            }
        }
    }

    /** A dedicated host with the Nether allowed keeps it open and ticking, as the official server does. */
    private boolean keepsNether() {
        return host.settings.dedicated() && host.settings.allowNether;
    }

    public Realm of(World world) {
        if (world == home.world) {
            return home;
        }
        for (Realm r : others.values()) {
            if (r.world == world) {
                return r;
            }
        }
        return null;
    }

    public List<Realm> all() {
        List<Realm> out = new ArrayList<>();
        out.add(home);
        out.addAll(others.values());
        return out;
    }

    /**
     * The world of a dimension: the one the host has, else {@code offered} (a world the game or a
     * mod just built for it), else a new one beside the home world; {@code null} when the game knows
     * no such dimension.
     */
    World world(int dimension, World offered) {
        if (dimension == home.world.dimension.id) {
            return home.world;
        }
        Realm r = others.get(dimension);
        if (r == null) {
            World w = offered;
            if (w == null) {
                Dimension d = Dimension.fromId(dimension);
                if (d == null) {
                    return null;
                }
                w = new World(home.world, d);
            }
            r = new Realm(host, w);
            w.addEventListener(r.changes);
            for (Object e : lazuria.multiplayer.rules.ListSnapshot.taken(w.entities)) {
                r.entities.add((net.minecraft.entity.Entity) e);
            }
            others.put(dimension, r);
            host.log("dimension " + dimension + " opened for guests");
        }
        return r.world;
    }

    /**
     * Ticks the worlds the game does not, each with the player context on a guest who is there, in the
     * official server's order: the world's tick, then its entities.
     */
    void tick() {
        for (Realm r : all()) {
            if (r.fields != null) {
                r.fields.tick(host, r.world, host.ticks);
            }
            if (r == game) {
                r.emptySince = -1;
                continue;
            }
            List<Guest> there = host.playingIn(r.world);
            if (there.isEmpty() && keepsNether() && r.world.dimension.id == -1) {
                tickWorld(r);
                continue;
            }
            if (there.isEmpty()) {
                r.emptySince = r.emptySince < 0 ? host.ticks : r.emptySince;
                if (r != home && host.ticks - r.emptySince > 600) {
                    close(r);
                }
                continue;
            }
            r.emptySince = -1;
            PlayerContext.run(host, there.get(0).player, () -> tickWorld(r), true);
        }
    }

    /** A world the game does not tick (world, whether it starts): the mods' tick handlers are told of each world. */
    private static final String WORLD_TICK = "hosting.world-tick";

    private void tickWorld(Realm r) {
        if (host.settings.dedicated()) {
            r.world.difficulty = host.settings.spawnMonsters ? 1 : 0;
        }
        lazuria.core.Hooks.fire(WORLD_TICK, r.world, true);
        r.world.setAllowedMobSpawns((host.settings.dedicated() ? r.world.difficulty : host.mc.options.difficulty) > 0, true);
        r.world.tick();
        Weather.ticked(host, r.world);
        // the official server lights each of its worlds after its tick, before its entities (rule dimensions.lighting)
        while (host.settings.dedicated() && r.world.doLightUpdates()) {
            continue;
        }
        r.world.tickEntities();
        lazuria.core.Hooks.fire(WORLD_TICK, r.world, false);
    }

    private void close(Realm r) {
        save(r.world);
        detach(r);
        others.values().remove(r);
        lazuria.core.Hooks.fire("hosting.world-left", r.world); // what mods keep of it goes (rule worlds.left-forgotten)
        host.log("dimension " + r.world.dimension.id + " closed: nobody there");
    }

    private static void detach(Realm r) {
        r.world.removeEventListener(r.changes);
        ChunkResidency.forget(r.world);
    }

    /** A LAN host can close while a guest still has an anchor in another dimension. */
    void detachAll() {
        all().forEach(Realms::detach);
    }

    /** At the earlier world-set hook the LAN host was still keeping its worlds for the last save. */
    void left(World current) {
        if (lazuria.multiplayer.game.wire.Payloads.mods125()) {
            for (Realm realm : all()) {
                if (realm.world != current) {
                    lazuria.core.Hooks.fire("hosting.world-left", realm.world);
                }
            }
        }
    }

    /** True for a world the host ticks itself: its saves are the host's (chunks and data, not level.dat's player). */
    boolean other(World world) {
        Realm r = of(world);
        return r != null && r != game;
    }

    void save(World world) {
        if (!host.savingOff) {
            world.getChunkSource().save(true, null);
            world.savedDataStorage.save();
        }
    }

    /** Saves every world the game does not (the game saves its own). */
    void saveOthers() {
        for (Realm r : all()) {
            if (r != game) {
                save(r.world);
            }
        }
    }

    /** A guest's player now lives in another world: the guest's client follows, as after a respawn. */
    void moved(Guest g, World from) {
        Realm old = of(from);
        if (old != null) {
            old.entities.forget(g);
        }
        // as the official server's transfer: respawn, the old square unloaded, the new one announced, the place,
        // the time, then the inventory (rule dimensions.portal-order)
        if (!g.respawnSent) {
            g.send(new PlayerRespawnPacket((byte) g.player.world.dimension.id));
        }
        g.respawnSent = false;
        g.view.reset(from);
        g.view.join();
        g.place();
        g.sendTime(g.player.world.getTime());
        g.player.listen(g.player.playerMenu);
        g.lastHealth = Integer.MIN_VALUE; // and its health again, at the end of its tick (rule dimensions.portal-order)
        host.log(g.name + " moved to dimension " + g.player.world.dimension.id + " at " + (int) g.player.x + " "
                + (int) EntityViews.feet(g.player) + " " + (int) g.player.z);
    }
}
