package lazuria.mods.bridge125.api.era;

import lazuria.mods.bridge125.api.Channels;
import lazuria.mods.bridge125.api.ModPackets;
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
     * 1.2.5's {@code NetClientHandler.addToSendQueue}: a custom payload goes to the Lazuria host this client
     * joined through its side channel ({@link Channels}), as Beta has no packet 250; another server has no
     * such channel and gets nothing, as a 1.2.5 server ignores a channel it does not know. A mod's own packet
     * goes the same way ({@link ModPackets}). Any other packet is Beta's to send.
     */
    public static void send(ClientNetworkHandler handler, Packet packet) {
        if (Channels.isPayload(packet)) {
            Channels.send(packet);
        } else if (ModPackets.owns(packet)) {
            ModPackets.send(packet);
        } else {
            handler.sendPacket(packet);
        }
    }

    /**
     * 1.2.5's {@code Packet.addIdClassMapping}. A packet number a classic mod's packet already holds (a classic pack's
     * RedPower and RedPower 1.2.5 both take 211) stays the classic mod's; the 1.2.5 packet takes the highest
     * free number below 256 instead, named on the log. Host and guest choose alike, and a Lazuria host carries the
     * packet on its side channel under that number ({@link ModPackets}). Beta's own connection takes it from neither side:
     * one a guest sent there was acted on as the host's own client, past what the channel asks of a guest's.
     */
    public static void register(int id, boolean client, boolean server, Class<?> type) {
        try {
            lazuria.hooks.b173.Access.registry_packet(id, false, false, type); // the number alone: none is read off Beta's stream
            ModPackets.numbered(id, type);
        } catch (IllegalArgumentException taken) {
            for (int free = 255; free > 0; free--) {
                try {
                    lazuria.hooks.b173.Access.registry_packet(free, false, false, type);
                    ModPackets.numbered(free, type);
                    lazuria.mods.bridge125.api.ModLoader.getLogger().warning("1.2.5 bridge: packet " + id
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
