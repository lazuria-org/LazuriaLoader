package lazuria.multiplayer.game.modcode;

import lazuria.multiplayer.game.server.Host;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.Entity;

/** The host's answer to a mod entity's read of the game's player (rule {@code mods.local-player}). */
public final class NearestPlayer {
    private NearestPlayer() {
    }

    /**
     * The real player nearest {@code reader} in its world, when the reader is an entity of a host's world and
     * no guest's action runs (an action already points the game's player at its guest); else {@code player}.
     */
    public static Object of(Object player, Object reader) {
        Host host = Host.running;
        if (host == null || host.context != null || !(reader instanceof Entity) || reader instanceof ClientPlayerEntity) {
            return player;
        }
        Entity at = (Entity) reader;
        if (at.world == null || host.realms.of(at.world) == null) {
            return player;
        }
        Object best = player;
        double far = Double.MAX_VALUE;
        for (Object o : at.world.players) {
            if (o instanceof ClientPlayerEntity && o != host.hidden) {
                Entity p = (Entity) o;
                double d = (p.x - at.x) * (p.x - at.x) + (p.y - at.y) * (p.y - at.y) + (p.z - at.z) * (p.z - at.z);
                if (d < far) {
                    far = d;
                    best = o;
                }
            }
        }
        return best;
    }
}
