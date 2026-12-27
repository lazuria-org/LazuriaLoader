package lazuli.loader.adapter.bridge125.api.era;

import lazuli.loader.adapter.bridge125.api.Channels;
import net.minecraft.client.network.handler.ClientNetworkHandler;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;

/** 1.2.5's packet handling members Beta lacks. */
public final class Packets {
    private Packets() {
    }

    /**
     * 1.2.5's {@code NetHandler.handleCustomPayload}, which a translated custom payload packet calls
     * when it is received. Beta has no such packet, so none is received; reaching here is an error.
     */
    public static void customPayload(PacketHandler handler, Packet packet) {
        throw new IllegalStateException("1.2.5 bridge: Beta 1.7.3 has no custom payload packet to receive");
    }

    /**
     * 1.2.5's {@code NetClientHandler.addToSendQueue}: a custom payload goes to the Lazuli host this client
     * joined through its side channel ({@link Channels}), as Beta has no packet 250; another server has no
     * such channel and gets nothing, as a 1.2.5 server ignores a channel it does not know. Any other packet
     * is Beta's to send.
     */
    public static void send(ClientNetworkHandler handler, Packet packet) {
        if (!Channels.isPayload(packet)) {
            handler.sendPacket(packet);
        } else {
            Channels.send(packet);
        }
    }

    /**
     * 1.2.5's {@code Packet.addIdClassMapping}. A packet number a classic mod's packet already holds (MangoPack's
     * RedPower and RedPower 1.2.5 both take 211) stays the classic mod's; the 1.2.5 packet takes the highest
     * free number below 256 instead, named on the log. A Lazuli host carries 1.2.5 mods' custom payloads on its
     * side channel, not their own packets, so the number never reaches a guest; host and guest choose alike.
     */
    public static void register(int id, boolean client, boolean server, Class<?> type) {
        try {
            lazuli.loader.hooks.b173.Access.registry_packet(id, client, server, type);
        } catch (IllegalArgumentException taken) {
            for (int free = 255; free > 0; free--) {
                try {
                    lazuli.loader.hooks.b173.Access.registry_packet(free, client, server, type);
                    lazuli.loader.adapter.bridge125.api.ModLoader.getLogger().warning("1.2.5 bridge: packet " + id
                            + " of " + type.getName() + " is a classic mod's; it takes " + free);
                    return;
                } catch (IllegalArgumentException alsoTaken) {
                    // the next number down
                }
            }
            throw taken;
        }
    }
}
