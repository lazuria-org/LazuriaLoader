package lazuria.multiplayer.game.world;

import java.io.DataInputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.joined.BuiltAnew;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.HostSettings;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.FieldTurns;
import lazuria.multiplayer.rules.FieldValues;
import lazuria.multiplayer.rules.MovedFields;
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
 * <p>A change goes only to a guest that has its chunk's data: one sent between the chunk's announcement
 * and its data would land on no block entity. When a chunk's data goes out, the fields the host has
 * changed since the mirror first saw that block entity follow it ({@link #sendMoved}), so a guest that
 * gets the chunk late (a join, a walk back, a chunk sent again) starts from the host's state. A snapshot
 * is kept while a guest has its chunk, not only within {@link #RANGE}: a change made while every guest
 * was farther away goes out when one comes back in range.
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
public final class BlockEntityFields {
    static final int EVERY = 10;
    private static final int RANGE = 80;
    /** Block entities compared in one tick at most; a crowded modded phase resumes at the first one left out. */
    static final int PER_TICK = 200;
    /** Ticks a block entity whose state flipped is compared every tick. */
    static final int HOT = 100;
    // A chunk can go out in the middle of a change that ends before this machine's next turn.
    private final Map<BlockEntity, Long> different = new IdentityHashMap<>();
    private final Map<BlockEntity, long[]> seen = new IdentityHashMap<>();
    private final Map<BlockEntity, String[]> texts = new IdentityHashMap<>();
    private final List<String> skip = new ArrayList<>();
    private final int[] changed = new int[PlainFields.MAX];
    private final Map<BlockEntity, Integer> hot = new IdentityHashMap<>();
    private final MovedFields<BlockEntity> moved = new MovedFields<>();
    private final Set<BlockEntity> every = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** The block entity whose screen each guest has open, once told its numbers. */
    private final Map<Guest, BlockEntity> shown = new IdentityHashMap<>();
    private final WorldChanges changes;
    private final FieldTurns turns = new FieldTurns(EVERY, PER_TICK);
    private boolean flipped;

    public BlockEntityFields(HostSettings settings, WorldChanges changes) {
        this.changes = changes;
        for (String name : settings.mirrorSkip.split(",")) {
            if (!name.trim().isEmpty()) {
                skip.add(name.trim());
            }
        }
    }

    /** On the host, every tick: the block entities whose turn it is. */
    public void tick(Host host, World world, long ticks) {
        List<Guest> guests = host.playingIn(world);
        if (guests.isEmpty()) {
            seen.clear();
            different.clear();
            texts.clear();
            hot.clear();
            shown.clear();
            moved.forget(BlockEntity::isRemoved);
            return;
        }
        int phase = (int) (ticks % EVERY);
        if (phase == 0) {
            seen.keySet().removeIf(be -> be.isRemoved() || !viewed(guests, be));
            different.keySet().removeIf(be -> be.isRemoved() || !viewed(guests, be));
            texts.keySet().retainAll(seen.keySet());
            hot.keySet().retainAll(seen.keySet());
            shown.keySet().retainAll(guests);
            moved.forget(BlockEntity::isRemoved);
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
            opens(world, g, open);
        }
        for (BlockEntity be : every) {
            if (!be.isRemoved() && ChunkView.placed(world, be) && near(guests, be) != null
                    && !skipped(be.getClass())) {
                compare(guests, be, PlainFields.of(be.getClass()));
            }
        }
        turns.visit(lazuria.multiplayer.rules.ListSnapshot.taken(world.blockEntities), phase, SideSplit.moddedMachines(),
                BlockEntity.class, be -> !be.isRemoved() && !every.contains(be) && near(guests, be) != null
                        && !skipped(be.getClass()) && ChunkView.placed(world, be),
                be -> compare(guests, be, PlainFields.of(be.getClass())));
        every.clear();
    }

    /**
     * A guest opens the screen of a block entity: the numbers its gauges read go to it as they stand. One that never changed
     * since anyone's client saw the block was never sent: the moon's boost of Thaumcraft's dark infuser showed as none.
     */
    private void opens(World world, Guest g, BlockEntity open) {
        if (open == null) {
            shown.remove(g);
        } else if (shown.get(g) != open && !skipped(open.getClass()) && ChunkView.placed(world, open)
                && MovedFields.reaches(g.view.filled(open.x, open.z))) {
            shown.put(g, open);
            Field[] fields = PlainFields.of(open.getClass());
            sendFields(g, open, MovedFields.numbers(PlainFields.types(fields), PlainFields.bits(fields, open), moved.since(open)));
        }
    }

    /** One block entity against its snapshot, updated in place; the changed fields go to the guests near it. */
    private void compare(List<Guest> guests, BlockEntity be, Field[] fields) {
        long[] bits = seen.get(be);
        String[] strings = texts.get(be);
        Long pending = different.remove(be);
        long correct = pending == null ? 0 : pending;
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
                    if ((correct & 1L << i) != 0 || !first && !Objects.equals(now, strings[i])) {
                        changed[count++] = i;
                    }
                    strings[i] = now;
                    continue;
                }
                long now = PlainFields.bits(fields[i], t, be);
                boolean differs = !first && now != bits[i];
                if (differs || (correct & 1L << i) != 0) {
                    changed[count++] = i;
                    flipped |= differs && (now == 0 || bits[i] == 0);
                }
                bits[i] = now;
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        if (count > 0) {
            long mask = 0;
            for (int n = 0; n < count; n++) {
                mask |= 1L << changed[n];
            }
            moved.changed(be, mask);
            send(guests, be, fields, bits, strings, count);
        }
        if (flipped) {
            hot.put(be, HOT);
            changes.touch(be); // its save data this tick too, behind these fields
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

    private static boolean viewed(List<Guest> guests, BlockEntity be) {
        for (Guest g : guests) {
            if (g.view.hasBlock(be.x, be.z)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Right after a chunk's data and save data went to {@code g}: the fields of {@code be} the host has
     * changed, at their values now, so the guest's copy starts from the host's state.
     */
    void sendMoved(Guest g, BlockEntity be) {
        if (!skipped(be.getClass())) {
            long sent = sendFields(g, be, moved.since(be));
            if (sent != 0) {
                different.merge(be, sent, (a, b) -> a | b);
            }
        }
    }

    /** Returns the fields sent outside the last common snapshot. */
    private long sendFields(Guest g, BlockEntity be, long mask) {
        if (mask == 0) {
            return 0;
        }
        long[] before = seen.get(be);
        String[] text = texts.get(be);
        long changedMask = 0;
        Field[] fields = PlainFields.of(be.getClass());
        long[] bits = new long[fields.length];
        String[] strings = new String[fields.length];
        int count = 0;
        try {
            for (int i = 0; i < fields.length; i++) {
                if ((mask >>> i & 1) == 0) {
                    continue;
                }
                Class<?> t = fields[i].getType();
                if (t == String.class) {
                    strings[i] = (String) fields[i].get(be);
                } else {
                    bits[i] = PlainFields.bits(fields[i], t, be);
                }
                if (before == null || before[i] != bits[i] || !Objects.equals(text == null ? null : text[i], strings[i])) {
                    changedMask |= 1L << i;
                }
                changed[count++] = i;
            }
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
        g.send(packet(be, fields, bits, strings, count));
        return changedMask;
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
        Packet packet = packet(be, fields, bits, strings, count);
        for (Guest g : guests) {
            if (MovedFields.reaches(g.view.filled(be.x, be.z))) {
                g.send(packet);
            }
        }
    }

    /** The fields message for the first {@code count} indices of {@link #changed}, in the chunk data's queue. */
    private Packet packet(BlockEntity be, Field[] fields, long[] bits, String[] strings, int count) {
        Packet packet = SyncPacket.of(SyncPacket.FIELDS, out -> {
            HostWire.writeFieldsHead(out, be.x, be.y, be.z, be.getClass().getName(), count);
            for (int n = 0; n < count; n++) {
                int i = changed[n];
                out.writeShort(i);
                FieldValues.write(out, fields[i].getType(), bits[i], strings == null ? null : strings[i]);
            }
        });
        packet.shouldDelay = true; // behind the chunk data and the save data
        return packet;
    }

    /** On a guest: the changed fields of the block entity at that place, when it is of the host's class. */
    public static void apply(MultiplayerWorld world, DataInputStream in) throws IOException {
        int[] at = HostWire.readPlace(in);
        int x = at[0];
        int y = at[1];
        int z = at[2];
        String type = in.readUTF();
        int count = in.readShort();
        BlockEntity be = world.getBlockEntity(x, y, z);
        Field[] fields = be != null && be.getClass().getName().equals(type) ? PlainFields.of(be.getClass()) : null;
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
                BuiltAnew.told(be, fields[i], value);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        if (redraw) {
            world.notifyRegionChanged(x, y, z, x, y, z);
        }
    }
}
