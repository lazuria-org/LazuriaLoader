package lazuria.multiplayer.game.joined;

import lazuria.api.Severity;
import lazuria.multiplayer.game.entities.SpawnPackets;
import lazuria.multiplayer.rules.MoveChecks;
import lazuria.multiplayer.rules.PlainText;
import lazuria.multiplayer.rules.ToldPlace;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.MathHelper;

/** Guest: the entities a host sends by their save data, and what of that data the game can live with. */
public final class HostSpawns {
    private HostSpawns() {
    }

    /** An entity the original protocol cannot spawn: built from its own save data, as a mob packet builds one. */
    static void spawn(MultiplayerWorld world, int id, NbtCompound nbt) {
        Entity entity = nbt.contains(SpawnPackets.CLASS) ? SpawnPackets.unregistered(world, nbt)
                : Entities.create(nbt, world);
        if (entity == null || !settled(entity)) {
            GuestSync.note(Severity.WARNING, "host spawned an unknown entity " + PlainText.logged(nbt.getString("id")));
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

    /** Gives an entity that read a host's data a look and a motion the game can end with; false when its place is none. */
    public static boolean settled(Entity entity) {
        entity.yaw = MoveChecks.looked(entity.yaw);
        entity.pitch = MoveChecks.looked(entity.pitch);
        entity.lastYaw = MoveChecks.looked(entity.lastYaw);
        entity.lastPitch = MoveChecks.looked(entity.lastPitch);
        entity.velocityX = ToldPlace.motion(entity.velocityX);
        entity.velocityY = ToldPlace.motion(entity.velocityY);
        entity.velocityZ = ToldPlace.motion(entity.velocityZ);
        return ToldPlace.there(entity.x, entity.y, entity.z);
    }
}
