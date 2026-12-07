package lazuli.loader.adapter.host.game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.packet.PlayerRespawnPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.world.World;
import net.minecraft.world.dimension.Dimension;

/**
 * The host's worlds, one per dimension, as the official server keeps one per dimension. The home
 * world is the one the game itself ticks. A guest who changes dimension (a nether portal, or a mod's
 * own travel, both of which build a world and hand it to the game) gets that dimension's world:
 * the host keeps the game on its own world, ticks the others itself with the player context on a
 * guest who is there, and sends the guest the respawn packet, the new chunks and its place. A world
 * nobody has been in for 30 s is saved and dropped.
 */
final class Realms {
    /** One dimension's world with its block and entity sync. */
    static final class Realm {
        final World world;
        final EntityViews entities;
        final WorldChanges changes;
        long emptySince = -1;

        Realm(Host host, World world) {
            this.world = world;
            this.entities = new EntityViews(host, world);
            this.changes = new WorldChanges(host, world, entities);
        }
    }

    private final Host host;
    final Realm home;
    private final Map<Integer, Realm> others = new LinkedHashMap<>();

    Realms(Host host) {
        this.host = host;
        this.home = new Realm(host, host.world);
        host.world.addEventListener(home.changes);
    }

    Realm of(World world) {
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

    List<Realm> all() {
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
            for (Object e : w.entities) {
                r.entities.add((net.minecraft.entity.Entity) e);
            }
            others.put(dimension, r);
            host.log("dimension " + dimension + " opened for guests");
        }
        return r.world;
    }

    /** Ticks the other dimensions, each with the player context on a guest who is there. */
    void tick() {
        for (java.util.Iterator<Realm> it = others.values().iterator(); it.hasNext();) {
            Realm r = it.next();
            List<Guest> there = host.playingIn(r.world);
            if (there.isEmpty()) {
                r.emptySince = r.emptySince < 0 ? host.ticks : r.emptySince;
                if (host.ticks - r.emptySince > 600) {
                    save(r.world);
                    r.world.removeEventListener(r.changes);
                    it.remove();
                    host.log("dimension " + r.world.dimension.id + " closed: nobody there");
                }
                continue;
            }
            r.emptySince = -1;
            host.as(there.get(0).player, () -> {
                r.world.setAllowedMobSpawns(host.mc.options.difficulty > 0, true);
                r.world.tickEntities();
                r.world.tick();
            });
        }
    }

    /** True for a world the host ticks itself: its saves are the host's (chunks and data, not level.dat's player). */
    boolean other(World world) {
        return world != home.world && of(world) != null;
    }

    void save(World world) {
        if (!host.savingOff) {
            world.getChunkSource().save(true, null);
            world.savedDataStorage.save();
        }
    }

    void saveOthers() {
        for (Realm r : others.values()) {
            save(r.world);
        }
    }

    /** A guest's player now lives in another world: the guest's client follows, as after a respawn. */
    void moved(Guest g, World from) {
        Realm old = of(from);
        if (old != null) {
            old.entities.forget(g);
        }
        g.send(new PlayerRespawnPacket((byte) g.player.world.dimension.id));
        g.view.reset();
        g.placeWhenFilled();
        g.view.tick(host.settings.chunksPerTick);
        WorldTimePacket time = new WorldTimePacket();
        time.time = g.player.world.getTime();
        g.send(time);
        g.player.listen(g.player.playerMenu);
        host.log(g.name + " moved to dimension " + g.player.world.dimension.id + " at " + (int) g.player.x + " "
                + (int) EntityViews.feet(g.player) + " " + (int) g.player.z);
    }
}
