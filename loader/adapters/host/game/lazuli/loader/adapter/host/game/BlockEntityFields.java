package lazuli.loader.adapter.host.game;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

/**
 * A block entity's state that its save data leaves out (a machine's running flag, a counter its
 * renderer reads) never reached guests: the host sends block entities as their save data. So every
 * {@link #EVERY} ticks the host compares the plain fields (primitives and strings, not static, not
 * final, declared below the game's block entity class) of each block entity within {@link #RANGE}
 * blocks of a guest with what it saw last, and sends the ones that changed; a guest sets them on its
 * copy and redraws the block when a flag changed. A field is sent only once it changed on the host,
 * so what a block entity set up once for itself (its own registration flags) stays the guest's.
 * {@code host.mirror_fields = false} turns it off, {@code host.mirror_skip} skips classes.
 */
final class BlockEntityFields {
    static final int EVERY = 5;
    private static final int RANGE = 80;
    private static final int MAX_FIELDS = 64;
    private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();
    private final Map<BlockEntity, Object[]> seen = new IdentityHashMap<>();
    private final List<String> skip = new ArrayList<>();

    BlockEntityFields(HostSettings settings) {
        for (String name : settings.mirrorSkip.split(",")) {
            if (!name.trim().isEmpty()) {
                skip.add(name.trim());
            }
        }
    }

    /** On the host, every {@link #EVERY} ticks. */
    void tick(Host host, World world, long ticks) {
        if (ticks % EVERY != 0) {
            return;
        }
        List<Guest> guests = host.playingIn(world);
        if (guests.isEmpty()) {
            seen.clear();
            return;
        }
        for (Iterator<BlockEntity> it = seen.keySet().iterator(); it.hasNext();) {
            BlockEntity be = it.next();
            if (be.isRemoved() || near(guests, be) == null) {
                it.remove();
            }
        }
        for (Object o : world.blockEntities) {
            BlockEntity be = (BlockEntity) o;
            if (be.isRemoved() || near(guests, be) == null || skipped(be.getClass())) {
                continue;
            }
            Field[] fields = fields(be.getClass());
            Object[] now = values(be, fields);
            Object[] before = seen.put(be, now);
            if (before == null) {
                continue;
            }
            List<Integer> changed = new ArrayList<>();
            for (int i = 0; i < now.length; i++) {
                if (!Objects.equals(now[i], before[i])) {
                    changed.add(i);
                }
            }
            if (!changed.isEmpty()) {
                send(guests, be, fields, now, changed);
            }
        }
    }

    private static Guest near(List<Guest> guests, BlockEntity be) {
        for (Guest g : guests) {
            double dx = g.player.x - be.x;
            double dz = g.player.z - be.z;
            if (dx * dx + dz * dz < RANGE * RANGE && g.view.hasBlock(be.x, be.z)) {
                return g;
            }
        }
        return null;
    }

    private boolean skipped(Class<?> type) {
        for (String name : skip) {
            if (name.endsWith("*") ? type.getName().startsWith(name.substring(0, name.length() - 1))
                    : type.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    private static void send(List<Guest> guests, BlockEntity be, Field[] fields, Object[] now, List<Integer> changed) {
        Packet packet = SyncPacket.of(SyncPacket.FIELDS, out -> {
            out.writeInt(be.x);
            out.writeShort(be.y);
            out.writeInt(be.z);
            out.writeUTF(be.getClass().getName());
            out.writeShort(changed.size());
            for (int i : changed) {
                out.writeShort(i);
                write(out, fields[i].getType(), now[i]);
            }
        });
        packet.shouldDelay = true; // behind the chunk data and the save data
        for (Guest g : guests) {
            if (g.view.hasBlock(be.x, be.z)) {
                g.send(packet);
            }
        }
    }

    /** On a guest: the changed fields of the block entity at that place, when it is of the host's class. */
    static void apply(MultiplayerWorld world, DataInputStream in) throws IOException {
        int x = in.readInt();
        int y = in.readShort();
        int z = in.readInt();
        String type = in.readUTF();
        int count = in.readShort();
        BlockEntity be = world.getBlockEntity(x, y, z);
        Field[] fields = be != null && be.getClass().getName().equals(type) ? fields(be.getClass()) : null;
        boolean redraw = false;
        for (int n = 0; n < count; n++) {
            int i = in.readShort();
            if (fields == null || i < 0 || i >= fields.length) {
                return; // another class here: the rest cannot be read
            }
            Object value = read(in, fields[i].getType());
            try {
                redraw |= fields[i].getType() == boolean.class && !value.equals(fields[i].get(be));
                fields[i].set(be, value);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        if (redraw) {
            world.notifyRegionChanged(x, y, z, x, y, z);
        }
    }

    private static Object[] values(BlockEntity be, Field[] fields) {
        Object[] out = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            try {
                out[i] = fields[i].get(be);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        return out;
    }

    /** The plain fields below the game's block entity class, in an order both sides compute alike. */
    static synchronized Field[] fields(Class<?> type) {
        Field[] cached = FIELDS.get(type);
        if (cached != null) {
            return cached;
        }
        List<Field> out = new ArrayList<>();
        for (Class<?> c = type; c != null && c != BlockEntity.class && c != Object.class; c = c.getSuperclass()) {
            Field[] declared = c.getDeclaredFields();
            Arrays.sort(declared, Comparator.comparing(f -> f.getName() + " " + f.getType().getName()));
            for (Field f : declared) {
                int m = f.getModifiers();
                if (!Modifier.isStatic(m) && !Modifier.isFinal(m) && plain(f.getType()) && out.size() < MAX_FIELDS) {
                    f.setAccessible(true);
                    out.add(f);
                }
            }
        }
        cached = out.toArray(new Field[0]);
        FIELDS.put(type, cached);
        return cached;
    }

    private static boolean plain(Class<?> t) {
        return t.isPrimitive() || t == String.class;
    }

    private static void write(DataOutputStream out, Class<?> t, Object v) throws IOException {
        if (t == String.class) {
            out.writeBoolean(v != null);
            if (v != null) {
                out.writeUTF((String) v);
            }
        } else if (t == boolean.class) {
            out.writeBoolean((Boolean) v);
        } else if (t == byte.class) {
            out.writeByte((Byte) v);
        } else if (t == short.class) {
            out.writeShort((Short) v);
        } else if (t == char.class) {
            out.writeChar((Character) v);
        } else if (t == int.class) {
            out.writeInt((Integer) v);
        } else if (t == long.class) {
            out.writeLong((Long) v);
        } else if (t == float.class) {
            out.writeFloat((Float) v);
        } else {
            out.writeDouble((Double) v);
        }
    }

    private static Object read(DataInputStream in, Class<?> t) throws IOException {
        if (t == String.class) {
            return in.readBoolean() ? in.readUTF() : null;
        } else if (t == boolean.class) {
            return in.readBoolean();
        } else if (t == byte.class) {
            return in.readByte();
        } else if (t == short.class) {
            return in.readShort();
        } else if (t == char.class) {
            return in.readChar();
        } else if (t == int.class) {
            return in.readInt();
        } else if (t == long.class) {
            return in.readLong();
        } else if (t == float.class) {
            return in.readFloat();
        }
        return in.readDouble();
    }
}
