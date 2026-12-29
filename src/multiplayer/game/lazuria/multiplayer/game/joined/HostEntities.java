package lazuria.multiplayer.game.joined;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import lazuria.hooks.b173.Access;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Guest: which entities of the joined world are the host's. The items this client's own world code put down (a
 * single-player mod's block entity ticking here, a pipe dropping what it carries) go, for the host sends every item there
 * is (rule {@code guest.items-owned}).
 *
 * <p>A creature the host took away goes, though its mod refuses (rule {@code guest.refused-removal}): Mo'Creatures let no
 * tamed one that has health be removed, as a guard against despawning. A horse out of a guest's sight stayed in its client
 * where it was last seen, and there were two once it came back.
 *
 * <p>The host's entities whose chunk went come back with it (rule {@code guest.waiting-entities}). The game keeps them
 * aside and tries the first of them ten times a tick. One that cannot come, for the host took it away or sent it anew
 * meanwhile, stayed the first for good: all behind it were not seen again until the guest joined anew.
 */
public final class HostEntities {
    private HostEntities() {
    }

    /**
     * A packet has put its entity in the world. The game remembers it as the host's by the number it had before, one
     * of this client's own count, and keeps one entity of a number: with that number taken it is not remembered, and
     * would not wait for its chunk.
     */
    @SuppressWarnings("unchecked")
    public static void put(MultiplayerWorld world, Entity entity) {
        Set<Object> hosts = (Set<Object>) Access.world_forced_entities(world);
        if (!hosts.add(entity)) {
            hosts.remove(entity);
            hosts.add(entity);
        }
        if (entity instanceof ItemEntity && ((ItemEntity) entity).item != null) {
            GroundPiles.told((ItemEntity) entity, ((ItemEntity) entity).item.size);
        }
    }

    static void tick(MultiplayerWorld world) {
        for (Object o : ((List<?>) world.entities).toArray()) {
            Entity e = (Entity) o;
            if (e instanceof ItemEntity && world.getEntity(e.networkId) != e) {
                world.removeEntity(e);
            } else if (e instanceof MobEntity && !(e instanceof PlayerEntity) && !e.removed && world.getEntity(e.networkId) != e) {
                world.removeEntity(e);
                e.removed = true; // though its own code will not have it
            }
        }
        back(world);
        GroundPiles.tick(world);
    }

    /** All that wait are tried, and those that are not the host's any more go. */
    private static void back(MultiplayerWorld world) {
        Set<?> waiting = (Set<?>) Access.world_waiting_entities(world);
        if (waiting.isEmpty()) {
            return;
        }
        Set<Object> there = Collections.newSetFromMap(new IdentityHashMap<>());
        there.addAll(world.entities);
        List<Object> all = new ArrayList<>(waiting);
        waiting.clear();
        for (Object each : all) {
            Entity entity = (Entity) each;
            if (!entity.removed && world.getEntity(entity.networkId) == entity && there.add(entity)) {
                world.addEntity(entity); // it waits on where its chunk is not there yet
            }
        }
    }
}
