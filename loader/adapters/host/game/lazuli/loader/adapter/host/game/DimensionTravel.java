package lazuli.loader.adapter.host.game;

import net.minecraft.world.World;

/**
 * A world change the game asks for while the host runs. Single player changes dimension by building
 * the new dimension's world and switching the whole game to it; a nether portal and a mod's own
 * travel both do. During a guest's action that would take the host's game away, so the switch is
 * refused and the guest's player moves to the host's world of that dimension instead, with the game's
 * world pointed there for the rest of the action. When the host's own player changes dimension, the
 * worlds the host ticks itself are saved first, so the new world reads what guests changed.
 */
final class DimensionTravel {
    private DimensionTravel() {
    }

    /** True when the game must not switch worlds. */
    static boolean worldSet(Host host, World next) {
        GuestPlayer p = host.context;
        if (p == null) {
            if (next != host.world) {
                host.realms.saveOthers();
            }
            return false;
        }
        if (next == null) {
            return true;
        }
        int dimension = next.dimension.id;
        World target = dimension == -1 && !host.settings.allowNether ? null : host.realms.world(dimension, next);
        if (target == null) {
            host.log(p.name + " cannot enter dimension " + dimension + " on this host; staying");
            target = p.world;
            p.dimension = target.dimension.id;
        }
        if (target != p.world) {
            leave(host, p, p.world);
        }
        host.mc.world = target;
        p.world = target;
        p.removed = false;
        if (!target.players.contains(p)) {
            target.addEntity(p);
        }
        return true;
    }

    /**
     * Takes the player out of the world it leaves for good: the game marks it removed and then
     * revives it, so the old world would keep it in its lists, ticked and seen, as single player
     * never notices (it drops the whole old world).
     */
    private static void leave(Host host, GuestPlayer p, World old) {
        if (p.inChunk) {
            old.getChunkAt(p.chunkX, p.chunkZ).removeEntity(p);
            p.inChunk = false;
        }
        old.entities.remove(p);
        old.players.remove(p);
        Realms.Realm realm = host.realms.of(old);
        if (realm != null) {
            realm.entities.remove(p);
        }
    }
}
