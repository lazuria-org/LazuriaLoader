package lazuli.loader.adapter.bridge125.api.forge.packets;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Forge 1.2.5's packet base: a mod's packet writes and reads its own data and builds the game packet that carries
 * it. Forge's own network id packets ride on it; the bridge carries a mod's custom payloads only.
 */
public abstract class ForgePacket {
    public abstract net.minecraft.network.packet.Packet getPacket();

    public abstract void writeData(DataOutputStream data) throws IOException;

    public abstract void readData(DataInputStream data) throws IOException;

    public abstract int getID();
}
