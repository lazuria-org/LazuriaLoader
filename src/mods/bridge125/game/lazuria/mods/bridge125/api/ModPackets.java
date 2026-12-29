package lazuria.mods.bridge125.api;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.packet.Packet;

/**
 * A 1.2.5 mod's own packets between a Lazuria host and its guests: classes a mod gave a number of 1.2.5's packet
 * table ({@code Packet.addIdClassMapping}; RedPower's 211 describes a block entity, its 212 is a click or a key in a
 * menu). Beta's connection would read such a number on its own thread and act on it as the host's client, not as the
 * guest who sent it, so the bridge carries the packet on its own channel: on the host it is read and handled as that
 * guest's action, and a block entity that describes itself with one is described to each guest behind its save data,
 * as a 1.2.5 server sends it.
 */
public final class ModPackets {
    /** The bridge's own channel for a mod's packet: its number, then what the packet writes. */
    public static final String CHANNEL = "Lazuria125Packet";
    private static final Map<Class<?>, Integer> NUMBERS = new HashMap<>();
    private static final Map<Integer, Class<?>> TYPES = new HashMap<>();

    private ModPackets() {
    }

    /** A mod's packet class took that number. */
    public static synchronized void numbered(int number, Class<?> type) {
        NUMBERS.put(type, number);
        TYPES.put(number, type);
    }

    /** Whether a 1.2.5 mod gave the packet's class its number. */
    public static synchronized boolean owns(Object packet) {
        return packet != null && NUMBERS.containsKey(packet.getClass());
    }

    /** A mod's packet to the host; false, and nothing sent, when this client is in no Lazuria host's world. */
    public static boolean send(Packet packet) {
        try {
            return Channels.send(CHANNEL, (byte[]) payload(packet)[1]);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The channel and data carrying a mod's packet, or null for any other packet. */
    static Object[] payload(Object packet) throws IOException {
        if (!owns(packet)) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        synchronized (ModPackets.class) {
            out.writeByte(NUMBERS.get(packet.getClass()));
        }
        ((Packet) packet).write(out);
        return new Object[] {CHANNEL, bytes.toByteArray()};
    }

    /** The packet read again and handled, on the host as the guest's action, on a guest as its client's. */
    static void received(byte[] data) throws ReflectiveOperationException, IOException {
        read(data).handle(ModLoader.getMinecraftInstance().getNetworkHandler());
    }

    /** A guest's packet, handled when it is of the class of that name, wherever the bridge moved it: true when it was. */
    public static boolean received(byte[] data, String allowed) throws ReflectiveOperationException, IOException {
        String type = type(data).getName();
        if (!type.equals(allowed) && !type.equals("era125." + allowed)) {
            return false;
        }
        received(data);
        return true;
    }

    private static synchronized Class<?> type(byte[] data) throws IOException {
        Class<?> type = data.length == 0 ? null : TYPES.get(data[0] & 0xFF);
        if (type == null) {
            throw new IOException("no 1.2.5 mod has a packet " + (data.length == 0 ? "of no byte" : data[0] & 0xFF));
        }
        return type;
    }

    /** The packet the channel's data carries, of the class that took its number. */
    static Packet read(byte[] data) throws ReflectiveOperationException, IOException {
        Class<?> type = type(data);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, 1, data.length - 1));
        Packet packet = (Packet) type.getConstructor().newInstance();
        packet.read(in);
        return packet;
    }
}
