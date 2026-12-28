package lazuria.multiplayer.game.entities;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.modcode.UnchangedSave;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.packet.Packet;

/**
 * What a Beta mod's creature has become since a guest first saw it (rule {@code entities.creature-state}). Its spawn has all
 * it saves; written for single player, it tells nobody of what changes after. A horse of Mo'Creatures that one player tamed
 * stayed wild, bare and nameless to another, whose clicks its own client then took for those on a wild one. What it saves
 * goes out again once it differs, without what the tracker tells or each side counts by itself.
 */
final class CreatureState {
    static final String KEY = "lazuria:creature";
    /** The tracker's, and the counters each side's own copy runs down. */
    private static final Set<String> APART = new HashSet<>(Arrays.asList("Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air",
            "OnGround", "HurtTime", "DeathTime", "AttackTime"));
    /** Of the tracker's updates, one in so many looks at it: a creature's is each third tick. */
    private static final int EVERY = 4;
    private final MobEntity creature;
    private byte[] told;
    private int updates;

    CreatureState(Entity entity) {
        boolean own = entity instanceof MobEntity && SideSplit.modClass(entity.getClass()) && Entities.getKey(entity) != null
                && !Boolean.TRUE.equals(Hooks.fire("hosting.era-class", entity.getClass().getName()).result());
        creature = own ? (MobEntity) entity : null;
    }

    /** What it saves now, for the guests that see it, when that is not what they know; null else. */
    Packet update() {
        if (creature == null || updates++ % EVERY != 0) {
            return null;
        }
        NbtCompound saved = UnchangedSave.call(creature, SideSplit::modClass, () -> saved(creature));
        NbtCompound state = new NbtCompound();
        for (Object each : saved.getValues()) {
            if (!APART.contains(((NbtElement) each).getName())) {
                state.put(((NbtElement) each).getName(), (NbtElement) each);
            }
        }
        NbtCompound message = new NbtCompound();
        message.putCompound(KEY, state);
        byte[] now = SyncPacket.nbt(message);
        if (Arrays.equals(now, told)) {
            return null;
        }
        told = now;
        return SyncPacket.entityFields(creature.networkId, now);
    }

    private static NbtCompound saved(Entity entity) {
        NbtCompound out = new NbtCompound();
        entity.writeNbtWithoutId(out);
        return out;
    }

    /** Guest: its copy reads what the host's saved, over what it keeps itself. */
    static void take(NbtCompound message, Entity entity) {
        NbtCompound own = saved(entity);
        for (Object each : message.getCompound(KEY).getValues()) {
            own.put(((NbtElement) each).getName(), (NbtElement) each);
        }
        entity.readNbt(own);
    }
}
