package lazuria.mods.bridge125.api;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.world.World;

/**
 * 1.2.5's block entity update packet (packet 132) between a Lazuria host and its guests. A mod's block entity may
 * describe itself with one ({@code getDescriptionPacket()}, Tube Stuff's retrievulator its output face), which
 * Forge 1.2.5's client hands to the guest's block entity there ({@code onDataPacket(connection, packet)}). Beta
 * has no packet 132, so the bridge carries its seven numbers on its own channel, right behind the block entity's
 * save data, and builds the packet again on the guest.
 */
public final class TileUpdates {
    /** The bridge's own channel for a block entity's update packet. */
    public static final String CHANNEL = "Lazuria125Tile";
    /** 1.2.5's block entity update packet, translated under its intermediary name, and its numbers in order. */
    private static final String PACKET = "C_01827895";
    private static final String[] FIELDS = {"f_91548410", "f_68982383", "f_91823214", "f_21431771", "f_18602289",
        "f_44710400", "f_93786025"};

    private TileUpdates() {
    }

    /** The channel and data carrying a block entity's update packet, or null for any other packet. */
    static Object[] payload(Object packet) throws ReflectiveOperationException, IOException {
        if (packet == null || !packet.getClass().getSimpleName().equals(PACKET)) {
            return null;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        for (String field : FIELDS) {
            out.writeInt(packet.getClass().getField(field).getInt(packet));
        }
        return new Object[] {CHANNEL, bytes.toByteArray()};
    }

    /** On a guest: the packet built again and handed to the block entity it names, when the guest has one. */
    static void received(Object connection, byte[] data) throws ReflectiveOperationException, IOException {
        Minecraft game = ModLoader.getMinecraftInstance();
        World world = game == null ? null : game.world;
        Class<?> type = lazuria.mods.bridge125.api.era.Vanilla.type(PACKET);
        Object packet = type.getConstructor().newInstance();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        for (String field : FIELDS) {
            type.getField(field).setInt(packet, in.readInt());
        }
        Object entity = world == null ? null : world.getBlockEntity(type.getField(FIELDS[0]).getInt(packet),
                type.getField(FIELDS[1]).getInt(packet), type.getField(FIELDS[2]).getInt(packet));
        for (Method m : entity == null ? new Method[0] : entity.getClass().getMethods()) {
            if (m.getName().equals("onDataPacket") && m.getParameterTypes().length == 2) {
                m.setAccessible(true);
                m.invoke(entity, connection, packet);
                return;
            }
        }
    }
}
