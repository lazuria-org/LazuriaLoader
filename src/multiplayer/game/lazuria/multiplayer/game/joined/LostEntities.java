package lazuria.multiplayer.game.joined;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;

/**
 * The host's entities that a mod's own code took out of a joined client (rule {@code guest.entity-returns}). Such code runs
 * there as in single player, on what the client knows so far: Better Than Wolves' windmill finds power on its axle before it
 * heard that it gives it itself, breaks off, and no guest ever saw one. Once an entity has been gone for a second and the
 * host still has it, it comes back. A missile that has hit is taken out by the host long before.
 */
final class LostEntities {
    private static final int BACK = 20;
    /** What the game gives a creature as it makes it. */
    private static final int HEALTH = 10;
    private static Map<Entity, Integer> gone = new IdentityHashMap<>();

    private LostEntities() {
    }

    static void left() {
        gone.clear();
    }

    static void tick(MultiplayerWorld world) {
        Map<Entity, Integer> still = new IdentityHashMap<>();
        for (Object each : new ArrayList<>((java.util.Collection<?>) Access.world_forced_entities(world))) {
            Entity entity = (Entity) each;
            if (!entity.removed || !SideSplit.modClass(entity.getClass()) || world.getEntity(entity.networkId) != entity) {
                continue;
            }
            int ticks = gone.getOrDefault(entity, 0) + 1;
            if (ticks < BACK) {
                still.put(entity, ticks);
            } else {
                entity.removed = false;
                alive(entity);
                if (!world.entities.contains(entity)) {
                    world.addEntity(entity);
                }
            }
        }
        gone = still;
    }

    /**
     * One that the mod killed here lives on the host, for that tells of a death and takes the dead away. Left dead it came
     * back for a tick each second and lay where it died: a Millenaire villager whose house this client had not yet.
     */
    private static void alive(Entity entity) {
        if (entity instanceof MobEntity && ((MobEntity) entity).health <= 0) {
            ((MobEntity) entity).health = HEALTH; // the host's own comes with its next change
            ((MobEntity) entity).deathTicks = 0;
            entity.setPosition(entity.lastKnownX / 32.0, entity.lastKnownY / 32.0 + 1.0 / 64.0, entity.lastKnownZ / 32.0);
        }
    }
}
