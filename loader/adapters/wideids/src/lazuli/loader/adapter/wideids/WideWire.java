package lazuli.loader.adapter.wideids;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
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
    private static volatile boolean waiting;
    private static final Set<Integer> UNKNOWN = new HashSet<>();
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
                synchronized (PENDING) {
                    PENDING.clear(); // entries of an earlier connection never meet their packet
                    waiting = false;
                }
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
                waiting = !PENDING.isEmpty();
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
            waiting = !PENDING.isEmpty();
        }
        for (int[] e : ready) {
            Access.world_packet_block(world, e[0], e[1], e[2], e[3], e[4]);
        }
    }

    /** Client: the latest waiting entry of each position, by {@link WideRegions#pos}. */
    static java.util.Map<Long, int[]> latest() {
        java.util.Map<Long, int[]> latest = new java.util.HashMap<>();
        synchronized (PENDING) {
            for (int[] e : PENDING) {
                latest.put(WideRegions.pos(e[0], e[1], e[2]), e);
            }
        }
        return latest;
    }

    /** Client: an entry whose packet wrote its place, so it waits no longer. */
    static void used(int[] entry) {
        synchronized (PENDING) {
            PENDING.remove(entry);
            waiting = !PENDING.isEmpty();
        }
    }

    /** Whether an entry waits for its packet: a cheap test before {@link #arrived}. */
    static boolean waiting() {
        return waiting;
    }

    /**
     * Client, as a block or blocks packet writes one block ({@code net.block-id}): the full id for
     * the low byte {@code id} that packet carries at {@code x y z}, when its entry waits (the latest
     * one there, which is the packet's own), else {@code id}. The entry is used up, so the game's
     * setter sees the host's block, as a singleplayer world would: never the low byte's block, whose
     * callback would build another mod's block entity there, nor an id with no block. A chunk packet
     * writes its bytes without callbacks; its entries apply after it
     * ({@link WideRegions#clearStale}, {@link #applyPending}).
     */
    static int arrived(int x, int y, int z, int id) {
        if (id < 0 || id > 255 || !waiting) {
            return id;
        }
        synchronized (PENDING) {
            for (int i = PENDING.size() - 1; i >= 0; i--) {
                int[] e = PENDING.get(i);
                if (e[0] == x && e[1] == y && e[2] == z) {
                    if ((e[3] & 0xFF) != id) {
                        return id;
                    }
                    PENDING.remove(i);
                    waiting = !PENDING.isEmpty();
                    return e[3];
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
