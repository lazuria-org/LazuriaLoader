package lazuria.multiplayer.game.joined;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.game.modcode.SideSplit;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entity;

/**
 * The host's entities that a mod's own code took out of a joined client (rule {@code guest.entity-returns}). Such code runs
 * there as in single player, on what the client knows so far: Better Than Wolves' windmill finds power on its axle before it
 * heard that it gives it itself, breaks off, and no guest ever saw one. Once an entity has been gone for a second and the
 * host still has it, it comes back. A missile that has hit is taken out by the host long before.
 */
final class LostEntities {
    private static final int BACK = 20;
    private static Map<Entity, Integer> gone = new IdentityHashMap<>();

    private LostEntities() {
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
                if (!world.entities.contains(entity)) {
                    world.addEntity(entity);
                }
            }
        }
        gone = still;
    }
}
