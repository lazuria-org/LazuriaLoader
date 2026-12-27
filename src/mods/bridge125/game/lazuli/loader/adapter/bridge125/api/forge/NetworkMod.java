package lazuli.loader.adapter.bridge125.api.forge;

import lazuli.loader.adapter.bridge125.api.BaseMod;

/** Forge 1.2.5's mod base for mods with network ids; neither side requires the other by default. */
public abstract class NetworkMod extends BaseMod {
    public boolean clientSideRequired() {
        return false;
    }

    public boolean serverSideRequired() {
        return false;
    }

    /** A packet of the mod's network id; single player receives none. */
    public void onPacketData(net.minecraft.network.Connection connection, short id, byte[] data) {
    }
}
