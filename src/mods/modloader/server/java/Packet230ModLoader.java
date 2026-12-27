import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import net.minecraft.network.PacketHandler;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;

/**
 * ModLoaderMP's packet (id 230): mod id, packet type, then int, float and string arrays, each with an
 * int count. Strings go out as their low bytes with an int length and come back in the platform
 * charset, as ModLoaderMP's own packet does.
 */
public class Packet230ModLoader extends Packet {
    private static final int LIMIT = 65535;

    public int modId;
    public int packetType;
    public int[] dataInt = new int[0];
    public float[] dataFloat = new float[0];
    public String[] dataString = new String[0];

    /** The game's packets declare no checked exception; an IOException still reaches the connection. */
    @Override
    public void read(DataInputStream in) {
        try {
            readData(in);
        } catch (IOException error) {
            throw Packet230ModLoader.<RuntimeException>sneaky(error);
        }
    }

    @Override
    public void write(DataOutputStream out) {
        try {
            writeData(out);
        } catch (IOException error) {
            throw Packet230ModLoader.<RuntimeException>sneaky(error);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable error) throws T {
        throw (T) error;
    }

    private void readData(DataInputStream in) throws IOException {
        modId = in.readInt();
        packetType = in.readInt();
        dataInt = new int[count(in.readInt(), "Integer data size")];
        for (int i = 0; i < dataInt.length; i++) {
            dataInt[i] = in.readInt();
        }
        dataFloat = new float[count(in.readInt(), "Float data size")];
        for (int i = 0; i < dataFloat.length; i++) {
            dataFloat[i] = in.readFloat();
        }
        dataString = new String[count(in.readInt(), "String data size")];
        for (int i = 0; i < dataString.length; i++) {
            byte[] bytes = new byte[count(in.readInt(), "String length")];
            in.read(bytes, 0, bytes.length);
            dataString[i] = new String(bytes);
        }
    }

    private void writeData(DataOutputStream out) throws IOException {
        check(dataInt == null ? 0 : dataInt.length, "Integer data size");
        check(dataFloat == null ? 0 : dataFloat.length, "Float data size");
        check(dataString == null ? 0 : dataString.length, "String data size");
        out.writeInt(modId);
        out.writeInt(packetType);
        out.writeInt(dataInt == null ? 0 : dataInt.length);
        for (int i = 0; dataInt != null && i < dataInt.length; i++) {
            out.writeInt(dataInt[i]);
        }
        out.writeInt(dataFloat == null ? 0 : dataFloat.length);
        for (int i = 0; dataFloat != null && i < dataFloat.length; i++) {
            out.writeFloat(dataFloat[i]);
        }
        out.writeInt(dataString == null ? 0 : dataString.length);
        for (int i = 0; dataString != null && i < dataString.length; i++) {
            check(dataString[i].length(), "String length");
            out.writeInt(dataString[i].length());
            out.writeBytes(dataString[i]);
        }
    }

    @Override
    public void handle(PacketHandler handler) {
        ServerPlayerEntity player = handler instanceof ServerPlayNetworkHandler
                ? lazuli.loader.adapter.modloader.server.Players.of((ServerPlayNetworkHandler) handler) : null;
        ModLoaderMp.HandleAllPackets(this, player);
    }

    /**
     * The size ModLoaderMP reports to the connection's send accounting: five header units, 32 per
     * int and float, and one plus the length of each string.
     */
    @Override
    public int getSize() {
        int size = 5;
        size += dataInt == null ? 0 : dataInt.length * 32;
        size += dataFloat == null ? 0 : dataFloat.length * 32;
        for (int i = 0; dataString != null && i < dataString.length; i++) {
            size += 1 + dataString[i].length();
        }
        return size;
    }

    private static int count(int value, String what) throws IOException {
        check(value, what);
        return value;
    }

    private static void check(int value, String what) throws IOException {
        if (value > LIMIT) {
            throw new IOException(String.format("%s of %d is higher than the max (%d).", what, value, LIMIT));
        }
    }
}
