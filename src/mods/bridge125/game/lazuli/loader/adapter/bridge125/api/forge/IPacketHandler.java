package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.network.Connection;

/** Receives a custom payload channel's data on a Lazuli host's connection; single player receives none. */
public interface IPacketHandler {
    void onPacketData(Connection connection, String channel, byte[] data);
}
