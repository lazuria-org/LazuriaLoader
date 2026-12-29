package lazuria.mods.wideids;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import lazuria.core.Hooks;
import lazuria.launch.LoginFeatures;
import lazuria.core.net.SideFrame;
import lazuria.hooks.b173.Access;
import lazuria.api.Diagnostics;
import lazuria.api.LoaderException;
import lazuria.api.Severity;

/**
 * The side channel of wide block ids. A client that wants them puts {@link #MAGIC} in its login
 * request's seed field, which the original server ignores; a server that keeps wide ids marks
 * that connection, answers with a hello, and right before every chunk, block or blocks packet it
 * sends there, sends the full ids above 255 of that packet's region in a packet of id
 * {@link #packetId}. The client keeps them until the game has handled the packet they precede,
 * then writes them over the low bytes it carried, the way it applies a block packet, so no frame
 * renders a low byte alone; then they are gone. Nothing reaches a connection that did not ask.
 *
 * <p>Payload, a {@link SideFrame}: {@code byte kind} (0 hello, 1 entries), {@code int count}, then per
 * entry {@code int x, ubyte y, int z, ushort id, ubyte metadata} ({@code src/multiplayer/formats/wide-ids.format}).
 */
public final class WideWire {
    /**
     * The side channel's packet id: {@code ids.extend.packet}, 208 by default (211, the first choice,
     * is a pack's own packet: a tile description packet of a wiring mod). Both peers must agree.
     */
    static int packetId = 208;
    /** The login seed a client that wants wide ids sends: "Lazuria" and the wide-ids feature bit. */
    public static final long MAGIC = LoginFeatures.PREFIX | LoginFeatures.WIDE_IDS;

    static Diagnostics diagnostics;
    static WideRegions regions;
    private static final Set<Object> NEGOTIATED = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static volatile boolean hello;
    private static final Object LOCK = new Object();
    /** The entries of the one packet the server sent them ahead of, until the game has handled it. */
    private static List<int[]> batch;
    private static volatile boolean waiting;
    private static final Set<Integer> UNKNOWN = new HashSet<>();
    private static java.lang.reflect.Method create;

    private WideWire() {
    }

    public static byte[] read(DataInputStream in) throws IOException {
        return SideFrame.readBytes(in, "wide-ids payload");
    }

    public static void write(DataOutputStream out, byte[] payload) throws IOException {
        SideFrame.writeBytes(out, payload);
    }

    public static int size(byte[] payload) {
        return 4 + payload.length;
    }

    /** Client: a hello marks the connection as negotiated; entries are written into the world. */
    public static void handle(Object handler, byte[] payload) {
        List<int[]> entries = decode(payload);
        if (entries == null) {
            hello = true;
            take(); // entries of an earlier connection never meet their packet
            diagnostics.log(Severity.INFO, "negotiated wide block ids with the server");
            return;
        }
        List<int[]> unmet = take();
        if (unmet != null && handler != null) {
            writeEntries(handler, unmet); // a packet no handler hook saw: its own entries, never the next packet's
        }
        synchronized (LOCK) {
            batch = entries;
            waiting = !entries.isEmpty();
        }
    }

    /** The waiting entries, now no longer waiting; {@code null} when none wait. */
    private static List<int[]> take() {
        synchronized (LOCK) {
            List<int[]> out = batch;
            batch = null;
            waiting = false;
            return out;
        }
    }

    /** A payload's entries ({@code x, y, z, id, metadata}), or {@code null} for a hello. */
    static List<int[]> decode(byte[] payload) {
        try (DataInputStream in = SideFrame.inflate(payload)) {
            int kind = in.readByte();
            int count = in.readInt();
            if (kind == 0) {
                return null;
            }
            if (count < 0 || count > SideFrame.MAX) {
                throw new IOException("wide-ids entry count " + count);
            }
            List<int[]> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                entries.add(new int[] {in.readInt(), in.readUnsignedByte(), in.readInt(), in.readUnsignedShort(),
                    in.readUnsignedByte()});
            }
            return entries;
        } catch (IOException error) {
            throw new LoaderException("wide-ids.payload", error.toString(), error);
        }
    }

    /**
     * Client, at the end of the game's chunk, block or blocks handler: the packet the waiting entries
     * came ahead of has written its low bytes (the server sends them right before it, in its queue),
     * so each entry applies where the world shows its low byte but not its full id, and none waits
     * longer. An entry is the packet's own and never another's: a low byte of 0 is also air, so an
     * entry kept past its packet would turn a later removal there back into its block.
     */
    static void applyPending(Object handler) {
        List<int[]> done = take();
        if (done != null && handler != null) {
            writeEntries(handler, done);
        }
    }

    private static void writeEntries(Object handler, List<int[]> entries) {
        Object world = Access.client_world(handler);
        for (int[] e : entries) {
            int shown = (Integer) Access.world_block(world, e[0], e[1], e[2]);
            Object chunk = WideStorage.own ? Access.world_chunk(world, e[0] >> 4, e[2] >> 4) : null;
            if (waits(keeper(chunk, chunk == null ? null : Access.chunk_blocks(chunk)), e, shown)) {
                Access.world_packet_block(world, e[0], e[1], e[2], e[3], e[4]);
            }
        }
    }

    /**
     * The chunk when it keeps its low bytes in the game's array, else null: StationAPI's keeps its blocks in sections of
     * its own and has none, and a guest's game ended as the first wide block arrived in one.
     */
    static Object keeper(Object chunk, Object lowBytes) {
        return lowBytes == null ? null : chunk;
    }

    /**
     * Whether a cell that shows the id {@code shown} holds the entry's low byte and still waits for its full id. Where
     * the loader keeps the high bytes, the chunk is asked for the byte itself: the game's getter answers air for a low
     * byte that has no block, and a guest saw none at all where a wide block's chunk had just arrived (Railcraft's
     * loader and detector at 4094 and 4095, in a game with 1.2.5 mods alone).
     */
    static boolean waits(Object chunk, int[] e, int shown) {
        int low = chunk instanceof WideChunk ? ((WideChunk) chunk).lazuria$low(e[0] & 15, e[1], e[2] & 15) : shown;
        return shown != e[3] && (low & 0xFF) == (e[3] & 0xFF);
    }

    /** Client: the latest waiting entry of each position, by {@link WideRegions#pos}. */
    static java.util.Map<Long, int[]> latest() {
        java.util.Map<Long, int[]> latest = new java.util.HashMap<>();
        synchronized (LOCK) {
            for (int[] e : batch == null ? java.util.Collections.<int[]>emptyList() : batch) {
                latest.put(WideRegions.pos(e[0], e[1], e[2]), e);
            }
        }
        return latest;
    }

    /** Whether an entry waits for its packet: a cheap test before {@link #arrived}. */
    static boolean waiting() {
        return waiting;
    }

    /**
     * Client, as a block or blocks packet writes one block ({@code net.block-id}): the full id for
     * the low byte {@code id} that packet carries at {@code x y z}, when the packet's entries name
     * that place with that low byte, else {@code id}. So the game's
     * setter sees the host's block, as a singleplayer world would: never the low byte's block, whose
     * callback would build another mod's block entity there, nor an id with no block. A chunk packet
     * writes its bytes without callbacks; its entries apply after it
     * ({@link WideRegions#clearStale}, {@link #applyPending}).
     */
    static int arrived(int x, int y, int z, int id) {
        if (id < 0 || id > 255 || !waiting) {
            return id;
        }
        synchronized (LOCK) {
            for (int i = batch == null ? -1 : batch.size() - 1; i >= 0; i--) {
                int[] e = batch.get(i);
                if (e[0] == x && e[1] == y && e[2] == z) {
                    return (e[3] & 0xFF) == id ? e[3] : id;
                }
            }
        }
        return id;
    }

    /** Client: a block change to an id with no block here, which the game cannot apply, is dropped. */
    static void unknown(int x, int y, int z, int id) {
        synchronized (UNKNOWN) {
            if (UNKNOWN.add(id) && diagnostics != null) {
                diagnostics.log(Severity.WARNING, "dropped a block change to id " + id + " at " + x + " " + y + " "
                        + z + ": no block has that id here (first of its kind)");
            }
        }
    }

    /** Client: a stale wide id the jar-mod keeps in storage the loader could not find, left as it is. */
    static void stale(int x, int y, int z, int id) {
        synchronized (UNKNOWN) {
            if (UNKNOWN.add(-id) && diagnostics != null) {
                diagnostics.log(Severity.WARNING, "left a stale id " + id + " at " + x + " " + y + " " + z
                        + ": no chunk array holds its high byte (first of its kind)");
            }
        }
    }

    /** Whether this client received the server's hello. */
    public static boolean negotiated() {
        return hello;
    }

    static void requested(Object loginPacket) {
        Access.login_seed_set(loginPacket, LoginFeatures.request((Long) Access.login_seed(loginPacket),
                LoginFeatures.WIDE_IDS));
    }

    static void accepted(Object connection, Object loginPacket) {
        if (LoginFeatures.asked((Long) Access.login_seed(loginPacket), LoginFeatures.WIDE_IDS)) {
            synchronized (NEGOTIATED) {
                NEGOTIATED.add(connection);
            }
        }
    }

    /**
     * A joining player: a negotiated one gets the hello; any other is refused, since its client
     * would see only the low byte of every block above 255 (fail closed).
     */
    static void joined(Object player) {
        Object handler = Access.player_handler(player);
        if (marked(handler)) {
            diagnostics.log(Severity.INFO, "wide block ids negotiated with " + handler);
            Access.play_send(handler, hello());
            return;
        }
        diagnostics.log(Severity.INFO, "refused a client without wide block ids: " + handler);
        Access.play_disconnect(handler, "This server uses block ids above 255: join with the lazuria-loader and "
                + "ids.extend=on");
    }

    private static boolean marked(Object handler) {
        synchronized (NEGOTIATED) {
            return NEGOTIATED.contains(Access.play_connection(handler));
        }
    }

    /** Server, before a packet goes to a player: the full ids of the region it carries, when any is above 255. */
    static void sending(Object handler, Object packet) {
        if (packet.getClass().getName().equals(WideTransforms.PACKET.replace('/', '.')) || !marked(handler)) {
            return;
        }
        Object wide = precede(Access.entity_world(Access.play_player(handler)), packet);
        if (wide != null) {
            Access.play_send(handler, wide);
        }
    }

    /** Whether wide ids are on in this game ({@code ids.extend=on}). */
    public static boolean enabled() {
        return regions != null;
    }

    /** The hello a negotiated connection gets once, when it joins. */
    public static Object hello() {
        return packet(encode(0, new ArrayList<int[]>()));
    }

    /**
     * The packet of full ids that must precede a chunk, block or blocks packet to a negotiated peer,
     * in that packet's send queue (the game delays chunk data behind other packets), or {@code null}
     * when the packet carries no id above 255. The one place both servers (the original server and
     * the host) build it.
     */
    public static Object precede(Object world, Object packet) {
        List<int[]> entries = regions == null ? null : regions.entries(world, packet);
        if (entries == null || entries.isEmpty()) {
            return null;
        }
        Object wide = packet(encode(1, entries));
        Access.packet_delayed_set(wide, Access.packet_delayed(packet));
        return wide;
    }

    static byte[] encode(int kind, List<int[]> entries) {
        try {
            return SideFrame.deflate(kind, out -> {
                out.writeInt(entries.size());
                for (int[] e : entries) {
                    out.writeInt(e[0]);
                    out.writeByte(e[1]);
                    out.writeInt(e[2]);
                    out.writeShort(e[3]);
                    out.writeByte(e[4]);
                }
            });
        } catch (IOException error) {
            throw new LoaderException("wide-ids.payload", error.toString(), error);
        }
    }

    private static synchronized Object packet(byte[] payload) {
        try {
            if (create == null) {
                create = Class.forName(WideTransforms.PACKET.replace('/', '.'), true, Hooks.gameLoader())
                        .getMethod("create", byte[].class);
            }
            return create.invoke(null, (Object) payload);
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("wide-ids.packet", error.toString(), error);
        }
    }

    /** Registers the packet class with the game, at the lifecycle init; a taken id fails closed. */
    static void register() {
        try {
            Access.registry_packet(packetId, true, false,
                    Class.forName(WideTransforms.PACKET.replace('/', '.'), true, Hooks.gameLoader()));
        } catch (ClassNotFoundException error) {
            throw new LoaderException("wide-ids.packet", error.toString(), error);
        } catch (RuntimeException error) {
            throw new LoaderException("wide-ids.packet-id", "packet id " + packetId + " is taken by another mod ("
                    + error.getMessage() + "); set ids.extend.packet to a free id on every peer", error);
        }
    }
}
