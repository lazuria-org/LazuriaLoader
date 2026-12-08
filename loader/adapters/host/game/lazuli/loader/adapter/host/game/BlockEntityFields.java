package lazuli.loader.adapter.host.game;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lazuli.loader.adapter.host.FieldValues;
import lazuli.loader.adapter.host.HostWire;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.network.packet.Packet;
import net.minecraft.world.World;

/**
 * A block entity's state that its save data leaves out (a machine's running flag, a counter its
 * renderer reads) never reached guests: the host sends block entities as their save data. So the host
 * compares the plain fields (primitives and strings, not static, not final, declared below the game's
 * block entity class) of each block entity within {@link #RANGE} blocks of a guest with what it saw
 * last, every {@link #EVERY} ticks, and sends the ones that changed; a guest sets them on its copy and
 * redraws the block when a flag changed. A field is sent only once it changed on the host, so what a
 * block entity set up once for itself (its own registration flags) stays the guest's.
 *
 * <p>A change that flips a state (a flag, or a number leaving or reaching zero: an engine's stroke starting)
 * reaches guests on its tick, with the block entity's save data, and that block entity is then compared every
 * tick for {@link #HOT} ticks: a mod's client code that moves on its own once it knows the state (a piston's
 * stroke) starts when the host's does, as BuildCraft's own multiplayer packet starts it. The block entity of a
 * menu a guest has open is compared every tick too, as single player's screen reads it every frame.
 *
 * <p>Cost: each block entity is compared on its own tick of the period (its identity hash spreads them),
 * at most {@link #PER_TICK} a tick, against a snapshot kept as raw bits in one array per block entity
 * that the comparison updates in place, so a steady world allocates nothing here.
 * {@code host.mirror_fields = false} turns it off, {@code host.mirror_skip} skips classes.
 */
final class BlockEntityFields {
    static final int EVERY = 10;
    private static final int RANGE = 80;
    private static final int MAX_FIELDS = 64;
    /** Block entities compared in one tick at most; the rest wait for their next turn. */
    static final int PER_TICK = 200;
    /** Ticks a block entity whose state flipped is compared every tick. */
    static final int HOT = 100;
    private static final Map<Class<?>, Field[]> FIELDS = new HashMap<>();
    private final Map<BlockEntity, long[]> seen = new IdentityHashMap<>();
    private final Map<BlockEntity, String[]> texts = new IdentityHashMap<>();
    private final List<String> skip = new ArrayList<>();
    private final int[] changed = new int[MAX_FIELDS];
    private final Map<BlockEntity, Integer> hot = new IdentityHashMap<>();
    private final Set<BlockEntity> every = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    private final WorldChanges changes;
    private boolean flipped;

    BlockEntityFields(HostSettings settings, WorldChanges changes) {
        this.changes = changes;
        for (String name : settings.mirrorSkip.split(",")) {
            if (!name.trim().isEmpty()) {
                skip.add(name.trim());
            }
        }
    }

    /** On the host, every tick: the block entities whose turn it is. */
    void tick(Host host, World world, long ticks) {
        List<Guest> guests = host.playingIn(world);
        if (guests.isEmpty()) {
            seen.clear();
            texts.clear();
            hot.clear();
            return;
        }
        int phase = (int) (ticks % EVERY);
        if (phase == 0) {
            seen.keySet().removeIf(be -> be.isRemoved() || near(guests, be) == null);
            texts.keySet().retainAll(seen.keySet());
            hot.keySet().retainAll(seen.keySet());
        }
        hot.replaceAll((be, left) -> left - 1);
        hot.values().removeIf(left -> left <= 0);
        every.addAll(hot.keySet());
        for (Guest g : guests) {
            int[] at = g.menuBlock;
            BlockEntity open = at == null ? null : world.getBlockEntity(at[1], at[2], at[3]);
            if (open != null) {
                every.add(open);
            }
        }
        for (BlockEntity be : every) {
            if (!be.isRemoved() && ChunkView.placed(world, be) && near(guests, be) != null
                    && !skipped(be.getClass())) {
                compare(guests, be, fields(be.getClass()));
            }
        }
        int budget = PER_TICK;
        for (Object o : world.blockEntities) {
            BlockEntity be = (BlockEntity) o;
            if ((System.identityHashCode(be) & 0x7fffffff) % EVERY != phase || be.isRemoved() || every.contains(be)
                    || near(guests, be) == null || skipped(be.getClass()) || !ChunkView.placed(world, be)) {
                continue;
            }
            if (budget-- <= 0) {
                break;
            }
            compare(guests, be, fields(be.getClass()));
        }
        every.clear();
    }

    /** One block entity against its snapshot, updated in place; the changed fields go to the guests near it. */
    private void compare(List<Guest> guests, BlockEntity be, Field[] fields) {
        long[] bits = seen.get(be);
        String[] strings = texts.get(be);
        boolean first = bits == null;
        if (first) {
            bits = new long[fields.length];
            seen.put(be, bits);
        }
        int count = 0;
        flipped = false;
        try {
            for (int i = 0; i < fields.length; i++) {
                Class<?> t = fields[i].getType();
                if (t == String.class) {
                    if (strings == null) {
                        strings = new String[fields.length];
                        texts.put(be, strings);
                    }
                    String now = (String) fields[i].get(be);
                    if (!first && !Objects.equals(now, strings[i])) {
                        changed[count++] = i;
                    }
                    strings[i] = now;
                    continue;
                }
                long now = bits(fields[i], t, be);
                if (!first && now != bits[i]) {
                    changed[count++] = i;
                    flipped |= now == 0 || bits[i] == 0;
                }
                bits[i] = now;
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        if (count > 0) {
            send(guests, be, fields, bits, strings, count);
        }
        if (flipped) {
            hot.put(be, HOT);
            changes.touch(be); // its save data this tick too, behind these fields
        }
    }

    /** A primitive field's value as raw bits (floating point by its bit pattern). */
    private static long bits(Field f, Class<?> t, Object be) throws IllegalAccessException {
        if (t == int.class) {
            return f.getInt(be);
        } else if (t == boolean.class) {
            return f.getBoolean(be) ? 1 : 0;
        } else if (t == float.class) {
            return Float.floatToRawIntBits(f.getFloat(be));
        } else if (t == double.class) {
            return Double.doubleToRawLongBits(f.getDouble(be));
        } else if (t == long.class) {
            return f.getLong(be);
        } else if (t == byte.class) {
            return f.getByte(be);
        } else if (t == short.class) {
            return f.getShort(be);
        }
        return f.getChar(be);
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

    private void send(List<Guest> guests, BlockEntity be, Field[] fields, long[] bits, String[] strings, int count) {
        Packet packet = SyncPacket.of(SyncPacket.FIELDS, out -> {
            HostWire.writeFieldsHead(out, be.x, be.y, be.z, be.getClass().getName(), count);
            for (int n = 0; n < count; n++) {
                int i = changed[n];
                out.writeShort(i);
                FieldValues.write(out, fields[i].getType(), bits[i], strings == null ? null : strings[i]);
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
        int[] at = HostWire.readPlace(in);
        int x = at[0];
        int y = at[1];
        int z = at[2];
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
            Object value = FieldValues.read(in, fields[i].getType());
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
}
