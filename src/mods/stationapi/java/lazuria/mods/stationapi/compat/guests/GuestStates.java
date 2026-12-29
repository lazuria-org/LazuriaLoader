package lazuria.mods.stationapi.compat.guests;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import lazuria.api.AdapterContext;
import lazuria.mods.stationapi.compat.shape.Members;

/**
 * The block states of a host's blocks, for its guests (docs/resolver/worlds.md, "Guest worlds"). The original
 * protocol carries a block's number and metadata; StationAPI's mods also keep a state per block (a pipe's
 * connections, a machine's facing). After each block packet the host sends the states in its region that are not
 * their block's default, as the block's number and the state's place in that block's list, which both processes build from
 * the same mod; the guest writes each where it shows that block ({@code host-states.format}).
 */
public final class GuestStates {
    /** Fired on a host with the world, the places and whether they are a box; the result is the entries, or null. */
    static final String COLLECT = "hosting.states";
    /** Fired on a guest with the world and the entries' stream; the result is the box that changed, or null. */
    static final String APPLY = "hosting.states-received";

    /** At most this many come with a block or blocks packet; more come with a chunk packet, which carries its light. */
    private static final int SINGLE = 10;

    private GuestStates() {
    }

    /** StationAPI's state members, found from a block's own class. */
    private static final class Members {
        static Method manager;
        static Method defaultState;
        static Method states;
        static Method block;

        static synchronized void of(Object state) throws ReflectiveOperationException {
            if (manager == null) {
                ClassLoader loader = state.getClass().getClassLoader();
                String api = "net.modificationstation.stationapi.api.";
                Class<?> type = Class.forName(api + "block.StationFlatteningBlock", true, loader);
                defaultState = type.getMethod("getDefaultState");
                states = Class.forName(api + "state.StateManager", true, loader).getMethod("getStates");
                block = Class.forName(api + "block.AbstractBlockState", true, loader).getMethod("getBlock");
                manager = type.getMethod("getStateManager");
            }
        }
    }

    /** Answers the host and the guest, when StationAPI is bridged. */
    public static void listen(AdapterContext context) {
        GuestWorlds.events = context.events();
        context.events().on(COLLECT, 0, e -> e.result(collect(e.arg(0), (int[]) e.arg(1), (Boolean) e.arg(2))));
        context.events().on(APPLY, 0, e -> e.result(apply(e.arg(0), (DataInputStream) e.arg(1))));
    }

    /** {@code places}: a box {@code x0 y0 z0 x1 y1 z1} in one chunk, ends exclusive, or places, three numbers each. */
    private static byte[] collect(Object world, int[] places, boolean box) {
        List<int[]> entries = new ArrayList<>();
        Object chunk = GuestChunks.at(world, places[0] >> 4, places[2] >> 4);
        if (!GuestChunks.flattened(chunk)) {
            return null;
        }
        try {
            Object[] sections = (Object[]) GuestChunks.methods(chunk).sections.get(chunk);
            for (int i = 0; !box && i < places.length; i += 3) {
                add(entries, chunk, places[i], places[i + 1], places[i + 2]);
            }
            for (int s = 0; box && s < sections.length; s++) {
                int bottom = sections[s] == null ? 0 : (Integer) GuestChunks.methods(chunk).bottom.invoke(sections[s]);
                if (sections[s] == null || bottom >= places[4] || bottom + 16 <= places[1] || !varied(sections[s])) {
                    continue;
                }
                for (int x = places[0]; x < places[3]; x++) {
                    for (int z = places[2]; z < places[5]; z++) {
                        for (int y = Math.max(bottom, places[1]); y < Math.min(bottom + 16, places[4]); y++) {
                            add(entries, chunk, x, y, z);
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("block states: " + error, error);
        }
        return entries.isEmpty() ? null : encode(entries);
    }

    /** Whether the section's palette holds a state that is not its block's default. */
    private static boolean varied(Object section) throws ReflectiveOperationException {
        Predicate<Object> other = state -> {
            try {
                return !plain(state);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        };
        return (Boolean) section.getClass().getMethod("hasAny", Predicate.class).invoke(section, other);
    }

    private static boolean plain(Object state) throws ReflectiveOperationException {
        Members.of(state);
        return Members.defaultState.invoke(Members.block.invoke(state)) == state;
    }

    private static void add(List<int[]> out, Object chunk, int x, int y, int z)
            throws ReflectiveOperationException {
        Object state = GuestChunks.methods(chunk).chunkState.invoke(chunk, x & 15, y, z & 15);
        if (!plain(state)) {
            int place = states(Members.block.invoke(state)).indexOf(state);
            out.add(new int[] {x, y, z, (Integer) GuestChunks.methods(chunk).id.invoke(chunk, x & 15, y, z & 15), place});
        }
    }

    private static List<?> states(Object block) throws ReflectiveOperationException {
        return (List<?>) Members.states.invoke(Members.manager.invoke(block));
    }

    /** The entries {@code x y z id state} as a states message carries them. */
    public static byte[] encode(List<int[]> entries) {
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(entries.size());
            for (int[] e : entries) {
                out.writeInt(e[0]);
                out.writeByte(e[1]);
                out.writeInt(e[2]);
                out.writeShort(e[3]);
                out.writeShort(e[4]);
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return bytes.toByteArray();
    }

    /** A states message after the kind byte. */
    public static List<int[]> decode(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > 32768) {
            throw new IOException("block state count " + count);
        }
        List<int[]> entries = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            entries.add(new int[] {in.readInt(), in.readUnsignedByte(), in.readInt(), in.readUnsignedShort(),
                in.readUnsignedShort()});
        }
        return entries;
    }

    /**
     * Those in the chunk of the first: one message is one chunk's. The box it changed is redrawn whole, and one from end to
     * end of the world never was done.
     */
    public static List<int[]> ofOneChunk(List<int[]> entries) {
        List<int[]> out = new ArrayList<>();
        for (int[] e : entries) {
            if (e[0] >> 4 == entries.get(0)[0] >> 4 && e[2] >> 4 == entries.get(0)[2] >> 4) {
                out.add(e);
            }
        }
        return out;
    }

    private static int[] apply(Object world, DataInputStream in) {
        int[] box = null;
        try {
            List<int[]> entries = ofOneChunk(decode(in));
            for (int[] e : entries) {
                Object chunk = GuestChunks.at(world, e[0] >> 4, e[2] >> 4);
                if (!GuestChunks.flattened(chunk)) {
                    continue;
                }
                Object block = GuestChunks.block(chunk, e[3]);
                if (block == null || (Integer) GuestChunks.methods(chunk).id.invoke(chunk, e[0] & 15, e[1], e[2] & 15) != e[3]) {
                    continue; // another block by now: its own packet brings its state
                }
                GuestChunks.Methods of = GuestChunks.methods(chunk);
                Members.of(of.chunkState.invoke(chunk, e[0] & 15, e[1], e[2] & 15));
                List<?> states = states(block);
                if (e[4] >= states.size()) {
                    continue;
                }
                if (entries.size() <= SINGLE) { // through the chunk, which lights a state's own light
                    of.chunkSet.invoke(chunk, e[0] & 15, e[1], e[2] & 15, states.get(e[4]));
                } else {
                    of.set.invoke(of.section.invoke(chunk, e[1], true), e[0] & 15, e[1] & 15, e[2] & 15, states.get(e[4]));
                }
                box = around(box, e);
            }
        } catch (IOException | ReflectiveOperationException error) {
            throw new IllegalStateException("the host's block states: " + error, error);
        }
        return box;
    }

    private static int[] around(int[] box, int[] e) {
        if (box == null) {
            return new int[] {e[0], e[1], e[2], e[0], e[1], e[2]};
        }
        for (int i = 0; i < 3; i++) {
            box[i] = Math.min(box[i], e[i]);
            box[i + 3] = Math.max(box[i + 3], e[i]);
        }
        return box;
    }
}
