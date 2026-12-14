package lazuli.loader.adapter.bridge125.api.era;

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
}
