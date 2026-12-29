package lazuria.multiplayer.game.wire;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import lazuria.core.net.SideFrame;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.game.guest.GuestHandler;
import lazuria.multiplayer.game.guest.Use;
import lazuria.multiplayer.game.joined.GuestSync;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.HostSettings;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

/**
 * The host side channel's packet, {@code host.packet} (209 by default), sent only on connections that asked
 * for it at login: a {@link SideFrame} whose messages {@link HostWire} writes and reads. Host to guest: the
 * id tables, block entities, spawns, menus, sounds, redraws and fields; guest to host: the declared menu.
 */
public final class SyncPacket extends Packet {
    public static final int HELLO = HostWire.HELLO;
    public static final int BLOCK_ENTITY = HostWire.BLOCK_ENTITY;
    public static final int SPAWN = HostWire.SPAWN;
    public static final int MENU = HostWire.MENU;
    public static final int SOUND = HostWire.SOUND;
    public static final int REDRAW = HostWire.REDRAW;
    public static final int FIELDS = HostWire.FIELDS;
    public static final int STATES = HostWire.STATES;
    public static final int MENU_DATA = HostWire.MENU_DATA;
    public static final int STACK_DATA = HostWire.STACK_DATA;
    public static final int ENTITY_FIELDS = HostWire.ENTITY_FIELDS;
    public static final int SCREEN = HostWire.SCREEN;
    public static final int DECLARE = HostWire.DECLARE;
    public static final int PAYLOAD = HostWire.PAYLOAD;
    public byte[] payload = new byte[0];

    public SyncPacket() {
    }

    private SyncPacket(byte[] payload) {
        this.payload = payload;
    }

    /** A malformed or oversized frame ends the connection, as the stream's own errors do. */
    @Override
    public void read(DataInputStream in) {
        try {
            payload = SideFrame.readBytes(in, "host side channel payload", lazuria.multiplayer.game.server.Host.running == null
                    ? SideFrame.MAX : lazuria.multiplayer.HeldSocket.FRAME); // a game that hosts reads guests alone
        } catch (IOException error) {
            throw SyncPacket.<RuntimeException>same(error);
        }
    }

    /**
     * The stream's own error, thrown as it is: the game's packets declare none, yet its reader and writer tell an ended
     * stream and a closed socket from a fault. Wrapped, a host that stopped was an "Internal exception" to its guests.
     */
    @SuppressWarnings("unchecked")
    private static <E extends Exception> E same(IOException error) throws E {
        throw (E) error;
    }

    @Override
    public void write(DataOutputStream out) {
        try {
            SideFrame.writeBytes(out, payload);
        } catch (IOException error) {
            throw SyncPacket.<RuntimeException>same(error);
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        try (DataInputStream in = SideFrame.inflate(payload)) {
            int kind = in.readByte();
            if (handler instanceof GuestHandler) {
                ((GuestHandler) handler).sideChannel(kind, in);
            } else {
                read(handler, kind, in);
            }
        } catch (IOException error) {
            throw new IllegalStateException("bad host side channel packet: " + error, error);
        }
    }

    /**
     * On a joined client: a message it cannot read, or that a mod's code fails at, ends the connection with its reason on the
     * screen, not the player's game (rule {@code guest.host-broken}).
     */
    private static void read(PacketHandler handler, int kind, DataInputStream in) {
        try {
            GuestSync.received(handler, kind, in);
        } catch (IOException | RuntimeException | LinkageError | StackOverflowError error) {
            lazuria.multiplayer.game.joined.HostPlans.broken(handler, kind, error);
        }
    }

    @Override
    public int getSize() {
        return 4 + payload.length;
    }

    interface Payload {
        byte[] bytes() throws IOException;
    }

    private static SyncPacket of(Payload payload) {
        try {
            return new SyncPacket(payload.bytes());
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    /** Registers the side channel's packet id ({@code host.packet}); an id another mod took stops the game. */
    public static void register(HostSettings settings, lazuria.api.AdapterContext context) {
        try {
            lazuria.hooks.b173.Access.registry_packet(settings.packet, true, true, SyncPacket.class);
        } catch (RuntimeException error) {
            throw context.diagnostics().fatal("host.packet-id", String.valueOf(settings.packet), "packet id "
                    + settings.packet + " is taken by another mod (" + error.getMessage()
                    + "); set host.packet to a free id on the host and every guest");
        }
    }

    public static SyncPacket of(int kind, SideFrame.Body body) {
        return of(() -> SideFrame.deflate(kind, body));
    }

    public static SyncPacket hello(String registry) {
        return of(() -> HostWire.hello(registry));
    }

    /** Save data, in the chunk data's (delayed) queue: behind the chunk and block changes it belongs to. */
    public static SyncPacket blockEntity(int x, int y, int z, byte[] nbt) {
        SyncPacket packet = of(() -> HostWire.blockEntity(x, y, z, nbt));
        packet.shouldDelay = true;
        return packet;
    }

    public static SyncPacket spawn(int id, byte[] nbt) {
        return of(() -> HostWire.spawn(id, nbt));
    }

    public static SyncPacket entityFields(int id, byte[] nbt) {
        return of(() -> HostWire.entityFields(id, nbt));
    }

    /** The window id of a menu a mod opened, and the action that opened it ({@link Use}). */
    public static SyncPacket menu(int windowId, String menuClass, int[] use, Object[] forge) {
        return of(() -> HostWire.menu(windowId, menuClass, use, forge));
    }

    public static SyncPacket sound(String name, double x, double y, double z, float volume, float pitch) {
        return of(() -> HostWire.sound(name, x, y, z, volume, pitch));
    }

    public static SyncPacket roster(String names, int places) {
        return of(() -> HostWire.roster(names, places));
    }

    public static SyncPacket redraw(int x, int y, int z) {
        return of(() -> HostWire.redraw(x, y, z));
    }

    /** A 1.2.5 mod's custom payload ({@link Payloads}); a channel or size 1.2.5 would refuse throws. */
    static SyncPacket payload(String channel, byte[] data) {
        return of(() -> HostWire.payload(channel, data));
    }

    public static SyncPacket declare(int windowId, String menuClass, int slots) {
        return of(() -> HostWire.declare(windowId, menuClass, slots));
    }

    public static byte[] nbt(NbtCompound tag) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            NbtIo.write(tag, out);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return bytes.toByteArray();
    }

    public static NbtCompound readNbt(DataInputStream in) throws IOException {
        return readNbt(HostWire.readNbt(in));
    }

    /** Save data a host sent, once it is found to be of a size and a depth (rule {@code net.message-bounds}). */
    public static NbtCompound readNbt(byte[] saved) throws IOException {
        try {
            return NbtIo.read(lazuria.multiplayer.modcode.MessageBounds.headed(new DataInputStream(
                    new java.io.ByteArrayInputStream(saved))));
        } catch (IllegalStateException beyond) {
            throw new IOException(beyond.getMessage(), beyond);
        }
    }
}
