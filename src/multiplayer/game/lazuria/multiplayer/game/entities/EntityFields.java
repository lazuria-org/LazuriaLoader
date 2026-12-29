package lazuria.multiplayer.game.entities;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Objects;
import lazuria.multiplayer.game.joined.HostSpawns;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.game.world.PlainFields;
import lazuria.multiplayer.rules.FieldValues;
import lazuria.multiplayer.rules.MoveChecks;
import lazuria.multiplayer.rules.ToldPlace;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.Packet;

/**
 * The state of a mod's entity it never registered (rule {@code entities.own-fields}). The game never saves such an entity,
 * so most mods save nothing of it, and its save data told a guest its class and place alone: BuildCraft's beams had no
 * ends and no texture there, and drawing one ended the guest's game. Its spawn carries the plain fields of its mod's own
 * classes too, and those that change follow at the entity's update interval. The game's own fields stay the tracker's,
 * but for the place of one that is no kind of the game's (no item, no arrow): the game's client sets an entity that is
 * moved on top of the blocks it touches, and showed a builder's robot and its light over the block they build.
 */
public final class EntityFields {
    private static final String KEY = "lazuria:fields";
    private static final String AT = "lazuria:at-";
    private static final ClassValue<Field[]> OWN = new ClassValue<Field[]>() {
        @Override
        protected Field[] computeValue(Class<?> type) {
            return PlainFields.of(type, SideSplit::modClass);
        }
    };
    private final Entity entity;
    private final Field[] fields;
    private final long[] bits;
    private final String[] texts;
    /** Whether its place goes with its fields, as it is. */
    final boolean placed;
    private final double[] at = new double[5];
    private int looks;
    /** The place of one that did not move goes again after so many looks: 21 ticks. */
    private static final int AGAIN = 7;

    /** What the entity's watchers know: its fields as it joined the world; each spawn has them as they are then. */
    EntityFields(Entity entity) {
        this.entity = entity;
        boolean own = !(entity instanceof PlayerEntity) && Entities.getKey(entity) == null;
        fields = own ? OWN.get(entity.getClass()) : new Field[0];
        bits = new long[fields.length];
        texts = new String[fields.length];
        placed = own && kind(entity.getClass()) == Entity.class;
        changed();
        moved();
    }

    /** The fields that changed since the last look, for the guests that see the entity; null when none did. */
    Packet update() {
        boolean[] changed = changed();
        // the guest's copy runs its mod's code too, and may have gone on from where the host's stopped
        boolean moved = placed && (moved() | (!entity.noClip && ++looks % AGAIN == 0));
        if (changed == null && !moved) {
            return null;
        }
        NbtCompound nbt = new NbtCompound();
        for (int i = 0; moved && i < at.length; i++) {
            nbt.putDouble(AT + i, at[i]);
        }
        changed = changed == null ? new boolean[fields.length] : changed;
        nbt.putByteArray(KEY, write(fields, bits, texts, changed));
        return SyncPacket.entityFields(entity.networkId, SyncPacket.nbt(nbt));
    }

    /** The game's class a mod's is built on. */
    private static Class<?> kind(Class<?> type) {
        Class<?> c = type;
        while (SideSplit.modClass(c)) {
            c = c.getSuperclass();
        }
        return c;
    }

    private boolean moved() {
        double[] now = {entity.x, entity.y, entity.z, entity.yaw, entity.pitch};
        boolean moved = !java.util.Arrays.equals(now, at);
        System.arraycopy(now, 0, at, 0, at.length);
        return moved;
    }

    private boolean[] changed() {
        boolean[] changed = null;
        for (int i = 0; i < fields.length; i++) {
            long now = bits(fields[i], entity);
            String text = text(fields[i], entity);
            if (now != bits[i] || !Objects.equals(text, texts[i])) {
                changed = changed == null ? new boolean[fields.length] : changed;
                changed[i] = true;
                bits[i] = now;
                texts[i] = text;
            }
        }
        return changed;
    }

    /** Puts all of them with the entity's spawn data. */
    static void put(NbtCompound nbt, Entity entity) {
        Field[] fields = OWN.get(entity.getClass());
        long[] bits = new long[fields.length];
        String[] texts = new String[fields.length];
        boolean[] all = new boolean[fields.length];
        for (int i = 0; i < fields.length; i++) {
            bits[i] = bits(fields[i], entity);
            texts[i] = text(fields[i], entity);
            all[i] = true;
        }
        nbt.putByteArray(KEY, write(fields, bits, texts, all));
    }

    private static byte[] write(Field[] fields, long[] bits, String[] texts, boolean[] which) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            for (int i = 0; i < fields.length; i++) {
                if (which[i]) {
                    out.writeByte(i);
                    FieldValues.write(out, fields[i].getType(), bits[i], texts[i]);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return bytes.toByteArray();
    }

    /** Guest: gives the entity the host's values. */
    static void take(NbtCompound nbt, Entity entity) {
        Field[] fields = OWN.get(entity.getClass());
        byte[] bytes = nbt.getByteArray(KEY);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            while (in.available() > 0) {
                int at = in.readUnsignedByte();
                if (at >= fields.length) {
                    return; // a field this class has not: the rest cannot be read
                }
                Field field = fields[at];
                field.set(entity, FieldValues.read(in, field.getType()));
            }
        } catch (IOException | IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Guest: fields of an entity it has changed on the host. */
    public static void received(MultiplayerWorld world, DataInputStream in) throws IOException {
        Entity entity = world.getEntity(in.readInt());
        NbtCompound nbt = SyncPacket.readNbt(in);
        if (entity != null && nbt.contains(CreatureState.KEY)) {
            double[] at = {entity.x, entity.y, entity.z};
            CreatureState.take(nbt, entity);
            if (!HostSpawns.settled(entity)) {
                entity.setPosition(at[0], at[1], at[2]);
            }
        } else if (entity != null && nbt.contains(PileCount.KEY)) {
            PileCount.take(nbt, entity);
        } else if (entity != null) {
            take(nbt, entity);
            if (nbt.contains(AT + 0) && !ToldPlace.there(nbt.getDouble(AT + 0), nbt.getDouble(AT + 1), nbt.getDouble(AT + 2))) {
                return;
            }
            if (nbt.contains(AT + 0)) {
                entity.setPositionAndAngles(nbt.getDouble(AT + 0), nbt.getDouble(AT + 1), nbt.getDouble(AT + 2),
                        MoveChecks.looked((float) nbt.getDouble(AT + 3)), MoveChecks.looked((float) nbt.getDouble(AT + 4)));
            } else {
                entity.setPosition(entity.x, entity.y, entity.z); // a beam works its box out of its ends there
            }
        }
    }

    private static long bits(Field field, Entity entity) {
        try {
            return field.getType() == String.class ? 0 : PlainFields.bits(field, field.getType(), entity);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String text(Field field, Entity entity) {
        try {
            return field.getType() == String.class ? (String) field.get(entity) : null;
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }
}
