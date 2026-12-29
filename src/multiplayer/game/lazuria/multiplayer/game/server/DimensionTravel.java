package lazuria.multiplayer.game.server;

import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.world.ChunkResidency;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * A world change the game asks for while the host runs. Single player changes dimension by building
 * the new dimension's world and switching the whole game to it; a nether portal and a mod's own
 * travel both do. During a guest's action that would take the host's game away, so the switch is
 * refused and the guest's player moves to the host's world of that dimension instead, with the game's
 * world pointed there for the rest of the action. When the host's own player changes dimension, the
 * game switches to the host's world of that dimension when the host has one (a guest is there), else
 * to the world it built, which the host keeps from then on; the world the player left stays loaded for
 * the guests in it, and the host ticks it.
 */
public final class DimensionTravel {
    private DimensionTravel() {
    }

    /** True when the game must not switch worlds. */
    static boolean worldSet(Host host, World next, String message, PlayerEntity traveller) {
        GuestPlayer p = host.context;
        if (p == null) {
            return traveller != null && traveller == host.mc.player && hostTravels(host, next, message);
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
            ChunkResidency.tripBegins();
        }
        host.mc.world = target;
        p.world = target;
        p.removed = false;
        if (!target.players.contains(p)) {
            // the official transfer sends the respawn before the new world takes the player and shows it what is there
            p.guest.send(new net.minecraft.network.packet.PlayerRespawnPacket((byte) target.dimension.id));
            p.guest.respawnSent = true;
            target.addEntity(p);
        }
        return true;
    }

    /**
     * The host's own player changes dimension ({@code Minecraft.changeDimension} hands the game a new
     * world with the player). True when the host switched the game to its own world of that dimension.
     */
    private static boolean hostTravels(Host host, World next, String message) {
        Realms.Realm from = host.realms.game;
        if (next == null || next == from.world || next.isMultiplayer || host.mc.world != from.world) {
            return false;
        }
        World target = host.realms.world(next.dimension.id, next);
        if (target == null) {
            return false;
        }
        leave(host, host.mc.player, from.world);
        host.realms.game = host.realms.of(target);
        host.log(host.mc.player.name + " (the host) moved to dimension " + target.dimension.id
                + (host.playingIn(from.world).isEmpty() ? "" : "; dimension " + from.world.dimension.id + " stays with its guests"));
        if (target == next) {
            return false;
        }
        host.mc.setWorld(target, message, host.mc.player);
        return true;
    }

    /**
     * Takes the player out of the world it leaves for good: the game marks it removed and then
     * revives it, so the old world would keep it in its lists, ticked and seen, as single player
     * never notices (it drops the whole old world).
     */
    static void leave(Host host, PlayerEntity p, World old) {
        if (p instanceof GuestPlayer) {
            lazuria.multiplayer.game.guest.GuestActions.stopDigging(((GuestPlayer) p).guest);
        }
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
