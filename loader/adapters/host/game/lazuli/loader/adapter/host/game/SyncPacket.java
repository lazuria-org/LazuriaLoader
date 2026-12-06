package lazuli.loader.adapter.host.game;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

/**
 * The host side channel, packet {@code host.packet} (209 by default), sent only on connections that asked for it at login.
 * Framing: {@code int length}, then a deflated payload: {@code byte kind} and the kind's fields.
 * Host to guest: {@link #HELLO} (the registry table), {@link #BLOCK_ENTITY}, {@link #SPAWN} (an
 * entity the original protocol has no spawn packet for), {@link #MENU} (the window id of a menu a
 * mod opened). Guest to host: {@link #DECLARE} (the menu class the guest's client has open).
 */
public final class SyncPacket extends Packet {
    static final int HELLO = 0;
    static final int BLOCK_ENTITY = 1;
    static final int SPAWN = 2;
    static final int MENU = 3;
    static final int DECLARE = 16;
    private static final int MAX = 1 << 21;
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
            int length = in.readInt();
            if (length < 0 || length > MAX) {
                throw new IOException("host side channel payload of " + length + " bytes");
            }
            payload = new byte[length];
            in.readFully(payload);
        } catch (IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
    }

    @Override
    public void write(DataOutputStream out) {
        try {
            out.writeInt(payload.length);
            out.write(payload);
        } catch (IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(payload)))) {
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

    interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    static SyncPacket of(int kind, Body body) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            out.writeByte(kind);
            body.write(out);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        return new SyncPacket(bytes.toByteArray());
    }

    static SyncPacket hello(String registry) {
        return of(HELLO, out -> {
            out.writeInt(1);
            writeLong(out, registry);
        });
    }

    static SyncPacket blockEntity(int x, int y, int z, byte[] nbt) {
        return of(BLOCK_ENTITY, out -> {
            out.writeInt(x);
            out.writeShort(y);
            out.writeInt(z);
            out.writeInt(nbt.length);
            out.write(nbt);
        });
    }

    static SyncPacket spawn(int id, byte[] nbt) {
        return of(SPAWN, out -> {
            out.writeInt(id);
            out.writeInt(nbt.length);
            out.write(nbt);
        });
    }

    /** The window id of a menu a mod opened, and the action that opened it: a block's place, or -1 y. */
    static SyncPacket menu(int windowId, String menuClass, int[] use) {
        return of(MENU, out -> {
            out.writeInt(windowId);
            out.writeUTF(menuClass);
            out.writeInt(use[0]);
            out.writeInt(use[1]);
            out.writeInt(use[2]);
        });
    }

    static SyncPacket declare(int windowId, String menuClass, int slots) {
        return of(DECLARE, out -> {
            out.writeInt(windowId);
            out.writeUTF(menuClass);
            out.writeInt(slots);
        });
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
        int length = in.readInt();
        if (length < 0 || length > MAX) {
            throw new IOException("nbt of " + length + " bytes");
        }
        byte[] raw = new byte[length];
        in.readFully(raw);
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(raw)));
    }

    /** A string longer than {@code writeUTF}'s 65,535 bytes. */
    static void writeLong(DataOutputStream out, String text) throws IOException {
        byte[] raw = text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        out.writeInt(raw.length);
        out.write(raw);
    }

    static String readLong(DataInputStream in) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX) {
            throw new IOException("text of " + length + " bytes");
        }
        byte[] raw = new byte[length];
        in.readFully(raw);
        return new String(raw, java.nio.charset.StandardCharsets.UTF_8);
    }
}
