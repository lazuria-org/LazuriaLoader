package lazuria.multiplayer.game.entities;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lazuria.core.Hooks;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.modcode.UnchangedSave;
import lazuria.multiplayer.rules.ToldThings;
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
    /** All it saves is in the message: what is not is gone, as a mod may save a thing only while there is one. */
    private static final String WHOLE = "lazuria:whole";
    /** The tracker's, and the counters each side's own copy runs down. */
    private static final Set<String> APART = new HashSet<>(Arrays.asList("Pos", "Motion", "Rotation", "FallDistance", "Fire", "Air",
            "OnGround", "HurtTime", "DeathTime", "AttackTime"));
    /** Of the tracker's updates, one in so many looks at it: a creature's is each third tick. */
    private static final int EVERY = 4;
    /** The most bytes it may save, before they are packed. */
    private static final int MOST = 2048;
    private Entity creature;
    private final ToldThings told = new ToldThings();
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
        Map<String, NbtElement> things = new LinkedHashMap<>();
        Map<String, byte[]> now = new LinkedHashMap<>();
        int size = 0;
        for (Object each : saved.getValues()) {
            NbtElement thing = (NbtElement) each;
            if (!APART.contains(thing.getName())) {
                NbtCompound alone = new NbtCompound();
                alone.put(thing.getName(), thing);
                byte[] bytes = SyncPacket.nbt(alone);
                things.put(thing.getName(), thing);
                now.put(thing.getName(), bytes);
                size += bytes.length;
            }
        }
        if (size > MOST) {
            creature = null;
            return null;
        }
        Set<String> changed = told.look(now);
        if (changed.isEmpty() && !told.tellsAll()) {
            return null;
        }
        NbtCompound tell = new NbtCompound();
        for (String name : changed) {
            tell.put(name, things.get(name));
        }
        NbtCompound message = new NbtCompound();
        message.putCompound(KEY, tell);
        message.putBoolean(WHOLE, told.tellsAll());
        return SyncPacket.entityFields(creature.networkId, SyncPacket.nbt(message));
    }

    /** Its watchers may know it wrongly: the next look tells them all. */
    void forget() {
        told.forget();
    }

    private static NbtCompound saved(Entity entity) {
        NbtCompound out = new NbtCompound();
        entity.writeNbtWithoutId(out);
        return out;
    }

    /** Guest: its copy reads what changed in the host's, over what it keeps itself. */
    static void take(NbtCompound message, Entity entity) {
        NbtCompound now = new NbtCompound();
        for (Object each : saved(entity).getValues()) {
            NbtElement own = (NbtElement) each;
            if (APART.contains(own.getName()) || !message.getBoolean(WHOLE)) {
                now.put(own.getName(), own);
            }
        }
        for (Object each : message.getCompound(KEY).getValues()) {
            now.put(((NbtElement) each).getName(), (NbtElement) each);
        }
        entity.readNbt(now);
    }
}
