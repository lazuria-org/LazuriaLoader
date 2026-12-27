package lazuli.loader.adapter.host.game;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import lazuli.loader.adapter.host.HostWire;
import lazuli.loader.core.net.SideFrame;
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
    static final int HELLO = HostWire.HELLO;
    static final int BLOCK_ENTITY = HostWire.BLOCK_ENTITY;
    static final int SPAWN = HostWire.SPAWN;
    static final int MENU = HostWire.MENU;
    static final int SOUND = HostWire.SOUND;
    static final int REDRAW = HostWire.REDRAW;
    static final int FIELDS = HostWire.FIELDS;
    static final int STATES = HostWire.STATES;
    static final int MENU_DATA = HostWire.MENU_DATA;
    static final int DECLARE = HostWire.DECLARE;
    static final int PAYLOAD = HostWire.PAYLOAD;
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
            payload = SideFrame.readBytes(in, "host side channel payload");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @Override
    public void write(DataOutputStream out) {
        try {
            SideFrame.writeBytes(out, payload);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        try (DataInputStream in = SideFrame.inflate(payload)) {
            int kind = in.readByte();
            if (handler instanceof GuestHandler) {
                ((GuestHandler) handler).sideChannel(kind, in);
            } else {
                GuestSync.received(handler, kind, in);
            }
        } catch (IOException error) {
            throw new IllegalStateException("bad host side channel packet: " + error, error);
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
    static void register(HostSettings settings, lazuli.loader.spi.AdapterContext context) {
        try {
            lazuli.loader.hooks.b173.Access.registry_packet(settings.packet, true, true, SyncPacket.class);
        } catch (RuntimeException error) {
            throw context.diagnostics().fatal("host.packet-id", String.valueOf(settings.packet), "packet id "
                    + settings.packet + " is taken by another mod (" + error.getMessage()
                    + "); set host.packet to a free id on the host and every guest");
        }
    }

    static SyncPacket of(int kind, SideFrame.Body body) {
        return of(() -> SideFrame.deflate(kind, body));
    }

    static SyncPacket hello(String registry) {
        return of(() -> HostWire.hello(registry));
    }

    /** Save data, in the chunk data's (delayed) queue: behind the chunk and block changes it belongs to. */
    static SyncPacket blockEntity(int x, int y, int z, byte[] nbt) {
        SyncPacket packet = of(() -> HostWire.blockEntity(x, y, z, nbt));
        packet.shouldDelay = true;
        return packet;
    }

    static SyncPacket spawn(int id, byte[] nbt) {
        return of(() -> HostWire.spawn(id, nbt));
    }

    /** The window id of a menu a mod opened, and the action that opened it ({@link Use}). */
    static SyncPacket menu(int windowId, String menuClass, int[] use, Object[] forge) {
        return of(() -> HostWire.menu(windowId, menuClass, use, forge));
    }

    static SyncPacket sound(String name, double x, double y, double z, float volume, float pitch) {
        return of(() -> HostWire.sound(name, x, y, z, volume, pitch));
    }

    static SyncPacket redraw(int x, int y, int z) {
        return of(() -> HostWire.redraw(x, y, z));
    }

    /** A 1.2.5 mod's custom payload ({@link Payloads}); a channel or size 1.2.5 would refuse throws. */
    static SyncPacket payload(String channel, byte[] data) {
        return of(() -> HostWire.payload(channel, data));
    }

    static SyncPacket declare(int windowId, String menuClass, int slots) {
        return of(() -> HostWire.declare(windowId, menuClass, slots));
    }

    static byte[] nbt(NbtCompound tag) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            NbtIo.write(tag, out);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return bytes.toByteArray();
    }

    static NbtCompound readNbt(DataInputStream in) throws IOException {
        return NbtIo.read(new DataInputStream(new java.io.ByteArrayInputStream(HostWire.readNbt(in))));
    }
}
