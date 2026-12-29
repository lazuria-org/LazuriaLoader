package lazuria.multiplayer.game.server;

import net.minecraft.network.packet.SpawnPointPacket;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/**
 * Where a world's compasses point (rule {@code worlds.spawn-moved}). The official server tells a player as it comes in and
 * never again, for nothing there moves the spawn. A mod's command does.
 */
final class WorldSpawn {
    private WorldSpawn() {
    }

    /** The packet, pointing to the world's spawn. */
    static SpawnPointPacket at(SpawnPointPacket point, World world) {
        Vec3i spawn = world.getSpawnPoint();
        point.x = spawn.x;
        point.y = spawn.y;
        point.z = spawn.z;
        return point;
    }

    /** At the end of a tick: a world whose spawn moved tells the guests in it. */
    static void tick(Host host) {
        for (Realms.Realm realm : host.realms.all()) {
            Vec3i spawn = realm.world.getSpawnPoint();
            if (realm.spawn != null && !realm.spawn.equals(spawn)) {
                host.playingIn(realm.world).forEach(g -> g.send(at(new SpawnPointPacket(), realm.world)));
            }
            realm.spawn = spawn;
        }
    }
}
