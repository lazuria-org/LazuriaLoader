package lazuria.multiplayer.game.entities;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Objects;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.game.world.PlainFields;
import lazuria.multiplayer.rules.FieldValues;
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
 * classes too, and those that change follow at the entity's update interval. The game's own fields stay the tracker's.
 */
public final class EntityFields {
    private static final String KEY = "lazuria:fields";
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

    /** What the entity's watchers know: its fields as it joined the world; each spawn has them as they are then. */
    EntityFields(Entity entity) {
        this.entity = entity;
        boolean own = !(entity instanceof PlayerEntity) && Entities.getKey(entity) == null;
        fields = own ? OWN.get(entity.getClass()) : new Field[0];
        bits = new long[fields.length];
        texts = new String[fields.length];
        changed();
    }

    /** The fields that changed since the last look, for the guests that see the entity; null when none did. */
    Packet update() {
        boolean[] changed = changed();
        if (changed == null) {
            return null;
        }
        NbtCompound nbt = new NbtCompound();
        nbt.putByteArray(KEY, write(fields, bits, texts, changed));
        return SyncPacket.entityFields(entity.networkId, SyncPacket.nbt(nbt));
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
                Field field = fields[in.readUnsignedByte()];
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
            CreatureState.take(nbt, entity);
        } else if (entity != null) {
            take(nbt, entity);
            entity.setPosition(entity.x, entity.y, entity.z); // a beam works its box out of its ends there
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
