package lazuli.loader.adapter.wideids;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import lazuli.loader.core.Hooks;
import lazuli.loader.core.net.LoginFeatures;
import lazuli.loader.hooks.b173.Access;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;

/**
 * The side channel of wide block ids. A client that wants them puts {@link #MAGIC} in its login
 * request's seed field, which the original server ignores; a server that keeps wide ids marks
 * that connection, answers with a hello, and right before every chunk, block or blocks packet it
 * sends there, sends the full ids above 255 of that packet's region in a packet of id
 * {@link #packetId}. The client keeps them until the game has handled the packet they precede,
 * then writes them over the low bytes it carried, the way it applies a block packet, so no frame
 * renders a low byte alone. Nothing reaches a connection that did not ask.
 *
 * <p>Payload, deflated: {@code byte kind} (0 hello, 1 entries), {@code int count}, then per entry
 * {@code int x, ubyte y, int z, ushort id, ubyte metadata}.
 */
public final class WideWire {
    /**
     * The side channel's packet id: {@code ids.extend.packet}, 208 by default (211, the first choice,
     * is a pack's own packet: a tile description packet of a wiring mod). Both peers must agree.
     */
    static int packetId = 208;
    /** The login seed a client that wants wide ids sends: "Lazuli" and the wide-ids feature bit. */
    public static final long MAGIC = LoginFeatures.PREFIX | LoginFeatures.WIDE_IDS;
    private static final int MAX_PAYLOAD = 1 << 21;

    static Diagnostics diagnostics;
    static WideRegions regions;
    private static final Set<Object> NEGOTIATED = Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());
    private static volatile boolean hello;
    private static final List<int[]> PENDING = new ArrayList<>();
    /** Block packets an entry waits for its own before it is dropped. */
    private static final int PATIENCE = 256;
    private static java.lang.reflect.Method create;

    private WideWire() {
    }

    public static byte[] read(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_PAYLOAD) {
            throw new IOException("wide-ids payload of " + length + " bytes");
        }
        byte[] payload = new byte[length];
        in.readFully(payload);
        return payload;
    }

    public static void write(DataOutputStream out, byte[] payload) throws IOException {
        out.writeInt(payload.length);
        out.write(payload);
    }

    public static int size(byte[] payload) {
        return 4 + payload.length;
    }

    /** Client: a hello marks the connection as negotiated; entries are written into the world. */
    public static void handle(Object handler, byte[] payload) {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(payload)))) {
            int kind = in.readByte();
            int count = in.readInt();
            if (kind == 0) {
                hello = true;
                diagnostics.log(Severity.INFO, "negotiated wide block ids with the server");
                return;
            }
            List<int[]> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                entries.add(new int[] {in.readInt(), in.readUnsignedByte(), in.readInt(), in.readUnsignedShort(),
                    in.readUnsignedByte(), 0});
            }
            synchronized (PENDING) {
                PENDING.addAll(entries);
            }
        } catch (IOException error) {
            throw new LoaderException("wide-ids.payload", error.toString(), error);
        }
    }

    /**
     * Client, at the end of the game's chunk, block or blocks handler: the entries whose packet has
     * arrived. The server sends entries just ahead of their packet, but chunk data travels in a
     * second, slower queue, so another packet may be handled between an entry and its own. An entry
     * applies once the world shows its id's low byte there (its packet wrote it); until then it
     * waits, for up to {@link #PATIENCE} handled packets.
     */
    static void applyPending(Object handler) {
        Object world = Access.client_world(handler);
        List<int[]> ready = new ArrayList<>();
        synchronized (PENDING) {
            for (java.util.Iterator<int[]> it = PENDING.iterator(); it.hasNext();) {
                int[] e = it.next();
                int shown = (Integer) Access.world_block(world, e[0], e[1], e[2]);
                if (shown == (e[3] & 0xFF) && shown != e[3]) {
                    ready.add(e);
                    it.remove();
                } else if (++e[5] > PATIENCE) {
                    it.remove();
                }
            }
        }
        for (int[] e : ready) {
            Access.world_packet_block(world, e[0], e[1], e[2], e[3], e[4]);
        }
    }

    /**
     * Client, after a chunk packet wrote its box, where the game keeps wide ids itself (a jar-mod's
     * own high bytes, {@code WideStorage.own} false): the packet wrote low bytes only and left that
     * storage's high bytes as they were, so a cell that held a wide id shows a stale one (an id of no
     * block, which the game's renderers fail on, or another block). Each cell of the box above 255
     * gets what the packet's entries say: an entry's id where one waits for that cell (a cell that
     * already shows it is left alone, with its block entity), else the low byte the packet carried.
     */
    static void clearStale(Object handler, Object packet, WideRegions regions) {
        int[] box = WideStorage.own ? null : regions.box(packet);
        Object world = box == null ? null : Access.client_world(handler);
        if (world == null) {
            return;
        }
        java.util.Map<Long, int[]> waiting = new java.util.HashMap<>();
        synchronized (PENDING) {
            for (int[] e : PENDING) {
                waiting.put(pos(e[0], e[1], e[2]), e);
            }
        }
        for (int cx = box[0] >> 4; cx <= box[3] - 1 >> 4; cx++) {
            for (int cz = box[2] >> 4; cz <= box[5] - 1 >> 4; cz++) {
                Object chunk = Access.world_chunk(world, cx, cz);
                for (int x = Math.max(box[0], cx * 16); x < Math.min(box[3], cx * 16 + 16); x++) {
                    for (int z = Math.max(box[2], cz * 16); z < Math.min(box[5], cz * 16 + 16); z++) {
                        for (int y = Math.max(0, box[1]); y < Math.min(128, box[4]); y++) {
                            settle(world, chunk, x, y, z, waiting.get(pos(x, y, z)));
                        }
                    }
                }
            }
        }
    }

    private static void settle(Object world, Object chunk, int x, int y, int z, int[] entry) {
        int id = (Integer) Access.chunk_get(chunk, x & 15, y, z & 15);
        if (entry != null && (entry[3] & 0xFF) == (id & 0xFF)) {
            synchronized (PENDING) {
                PENDING.remove(entry);
            }
            if (id != entry[3]) {
                Access.world_packet_block(world, x, y, z, entry[3], entry[4]);
            }
        } else if (id > 255) {
            Access.chunk_set(chunk, x & 15, y, z & 15, id & 0xFF,
                    (Integer) Access.nibble_get(Access.chunk_metadata(chunk), x & 15, y, z & 15));
        }
    }

    private static long pos(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | y & 0xFFF;
    }

    /**
     * Client, as a block or blocks packet writes one block: the full id when an entry for that place
     * with that low byte waits, which it then replaces. The game's setter runs the new block's own
     * callback, and a callback run for the low byte alone builds that block's block entity (another
     * mod's) where the full id's block needs its own. A chunk packet writes its bytes without
     * callbacks; its entries apply after it as before.
     */
    static int fullId(Object world, int x, int y, int z, int id) {
        if (id > 255 || id < 0) {
            return id;
        }
        synchronized (PENDING) {
            for (java.util.Iterator<int[]> it = PENDING.iterator(); it.hasNext();) {
                int[] e = it.next();
                if (e[0] == x && e[1] == y && e[2] == z && (e[3] & 0xFF) == id) {
                    it.remove();
                    return e[3];
                }
            }
        }
        return id;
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
            Access.play_send(handler, packet(encode(0, new ArrayList<int[]>())));
            return;
        }
        diagnostics.log(Severity.INFO, "refused a client without wide block ids: " + handler);
        Access.play_disconnect(handler, "This server uses block ids above 255: join with the lazuli-loader and "
                + "ids.extend=on");
    }

    private static boolean marked(Object handler) {
        synchronized (NEGOTIATED) {
            return NEGOTIATED.contains(Access.play_connection(handler));
        }
    }

    /** Server, before a packet goes to a player: the full ids of the region it carries, when any is above 255. */
    static void sending(Object handler, Object packet, WideRegions regions) {
        if (packet.getClass().getName().equals(WideTransforms.PACKET.replace('/', '.')) || !marked(handler)) {
            return;
        }
        List<int[]> entries = regions.entries(Access.entity_world(Access.play_player(handler)), packet);
        if (entries != null && !entries.isEmpty()) {
            Object wide = packet(encode(1, entries));
            // the same send queue as the packet it precedes: the game delays chunk data behind other packets
            Access.packet_delayed_set(wide, Access.packet_delayed(packet));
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
     * For a world served to a negotiated peer by other code than the original server: the packet of
     * full ids that must precede a chunk, block or blocks packet, in its send queue, or {@code null}
     * when the packet carries no id above 255.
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
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            out.writeByte(kind);
            out.writeInt(entries.size());
            for (int[] e : entries) {
                out.writeInt(e[0]);
                out.writeByte(e[1]);
                out.writeInt(e[2]);
                out.writeShort(e[3]);
                out.writeByte(e[4]);
            }
        } catch (IOException error) {
            throw new LoaderException("wide-ids.payload", error.toString(), error);
        }
        return bytes.toByteArray();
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
