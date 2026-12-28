package lazuria.multiplayer.game.entities;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.modcode.UnchangedSave;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.EggEntity;
import net.minecraft.entity.projectile.FireballEntity;
import net.minecraft.entity.projectile.SnowballEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.network.packet.Packet;

/**
 * What a Beta mod's creature has become since a guest first saw it (rule {@code entities.creature-state}). Its spawn has all
 * it saves; written for single player, it tells nobody of what changes after. A horse of Mo'Creatures that one player tamed
 * stayed wild, bare and nameless to another, whose clicks its own client then took for those on a wild one. What it saves
 * goes out again, each thing of it once it differs, without what the tracker tells or each side counts by itself. So does what else a mod
 * lets stand in the world, Better Than Wolves' windmill with its dyed blades; a missile is gone before it would matter, and
 * a thing that saves much, a ship with all its blocks, is told of as it comes alone.
 */
final class CreatureState {
    static final String KEY = "lazuria:creature";
    /** The tracker's, and the counters each side's own copy runs down. */
    private static final Set<String> APART = new HashSet<>(Arrays.asList("Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air",
            "OnGround", "HurtTime", "DeathTime", "AttackTime"));
    /** Of the tracker's updates, one in so many looks at it: a creature's is each third tick. */
    private static final int EVERY = 4;
    /** The most bytes it may save, before they are packed. */
    private static final int MOST = 2048;
    private Entity creature;
    /** Each thing it saves, by its name, as its watchers know it. */
    private final Map<String, byte[]> told = new HashMap<>();
    private int updates;

    CreatureState(Entity entity) {
        boolean own = !missile(entity) && SideSplit.modClass(entity.getClass()) && Entities.getKey(entity) != null
                && !Boolean.TRUE.equals(Hooks.fire("hosting.era-class", entity.getClass().getName()).result());
        creature = own ? entity : null;
    }

    private static boolean missile(Entity entity) {
        return entity instanceof ArrowEntity || entity instanceof SnowballEntity || entity instanceof EggEntity
                || entity instanceof FireballEntity || entity instanceof ItemEntity || entity instanceof PlayerEntity;
    }

    /** What of all it saves is no longer as the guests that see it know it; null when nothing is. */
    Packet update() {
        if (creature == null || updates++ % EVERY != 0) {
            return null;
        }
        NbtCompound saved = UnchangedSave.call(creature, SideSplit::modClass, () -> saved(creature));
        NbtCompound changed = new NbtCompound();
        int size = 0;
        boolean any = false;
        for (Object each : saved.getValues()) {
            NbtElement thing = (NbtElement) each;
            if (APART.contains(thing.getName())) {
                continue;
            }
            NbtCompound alone = new NbtCompound();
            alone.put(thing.getName(), thing);
            byte[] now = SyncPacket.nbt(alone);
            size += now.length;
            if (!Arrays.equals(now, told.put(thing.getName(), now))) {
                changed.put(thing.getName(), thing);
                any = true;
            }
        }
        if (size > MOST) {
            creature = null;
            told.clear();
            return null;
        }
        if (!any) {
            return null;
        }
        NbtCompound message = new NbtCompound();
        message.putCompound(KEY, changed);
        return SyncPacket.entityFields(creature.networkId, SyncPacket.nbt(message));
    }

    /** Its watchers may know it wrongly: the next look tells them all. */
    void forget() {
        told.clear();
    }

    private static NbtCompound saved(Entity entity) {
        NbtCompound out = new NbtCompound();
        entity.writeNbtWithoutId(out);
        return out;
    }

    /** Guest: its copy reads what changed in the host's, over what it keeps itself. */
    static void take(NbtCompound message, Entity entity) {
        NbtCompound own = saved(entity);
        for (Object each : message.getCompound(KEY).getValues()) {
            own.put(((NbtElement) each).getName(), (NbtElement) each);
        }
        entity.readNbt(own);
    }
}
