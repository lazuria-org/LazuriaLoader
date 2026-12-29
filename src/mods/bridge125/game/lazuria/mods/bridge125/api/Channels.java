package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import lazuria.mods.bridge125.api.era.moves.Flight;
import lazuria.mods.bridge125.api.forge.IConnectionHandler;
import lazuria.mods.bridge125.api.forge.MessageManager;
import lazuria.mods.bridge125.api.forge.MinecraftForge;
import lazuria.mods.bridge125.api.guests.GuestEvents;
import lazuria.mods.bridge125.api.guests.GuestKeys;
import lazuria.mods.bridge125.api.guests.NetworkFields;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;

/**
 * 1.2.5's custom payloads (packet 250) between a Lazuria host and its guests. Beta has no packet 250, so a
 * translated custom payload packet never reaches Beta's connection: the host's side channel carries its
 * channel and data ({@code hosting.*} sites, host-contract.md "Custom payloads"), and this class hands them
 * to the mods as ModLoader 1.2.5 and Forge 1.2.5 hand a packet 250: on a guest each channel's ModLoader mod
 * ({@code receiveCustomPacket}) and Forge handlers ({@code IPacketHandler}), on the host the Forge handlers
 * of the guest's connection. Forge's connection handlers and ModLoader's {@code serverConnect} hear of the
 * connection. Single player makes no connection, so none of this runs there.
 */
public final class Channels {
    /** 1.2.5's custom payload packet, translated from the player's 1.2.5 JAR under its intermediary name. */
    static final String PACKET = "C_96959155";
    /** Fired with a payload's channel and data; the host's side channel sends it when this client is a guest. */
    static final String SEND = "hosting.payload-send";
    private static final Map<Class<?>, Method> DESCRIPTIONS = new HashMap<>();

    private Channels() {
    }

    /** Whether a packet is 1.2.5's custom payload packet. */
    public static boolean isPayload(Packet packet) {
        return packet != null && packet.getClass().getSimpleName().equals(PACKET);
    }

    /** A mod's payload to the host; false when this client is in no Lazuria host's world. */
    public static boolean send(Packet packet) {
        Object[] payload = payload(packet);
        return send((String) payload[0], (byte[]) payload[1]);
    }

    /** A payload of the bridge's own to the host; false when this client is in no Lazuria host's world. */
    public static boolean send(String channel, byte[] data) {
        return Boolean.TRUE.equals(lazuria.core.Hooks.fire(SEND, channel, data).result());
    }

    /** {@code hosting.payload}: on a guest ({@code player} null) from its host, on the host from a guest. */
    public static void received(Object connection, Object player, String channel, byte[] data) throws Exception {
        if (channel.equals(lazuria.mods.bridge125.api.era.Menus.BUTTON_CHANNEL)) {
            if (player instanceof net.minecraft.entity.mob.player.PlayerEntity) { // the bridge's own: a guest's click
                lazuria.mods.bridge125.api.era.Menus.buttonFromGuest(
                        (net.minecraft.entity.mob.player.PlayerEntity) player, data);
            }
            return;
        }
        if (channel.equals(Flight.CHANNEL)) {
            if (player instanceof net.minecraft.entity.mob.player.PlayerEntity) { // the bridge's own: a guest flies or lands
                Flight.told((net.minecraft.entity.mob.player.PlayerEntity) player, data);
            }
            return;
        }
        if (channel.equals(lazuria.mods.bridge125.api.era.moves.HeldUse.CHANNEL)) {
            if (player instanceof net.minecraft.entity.mob.player.PlayerEntity) { // the bridge's own: a guest lets go
                lazuria.mods.bridge125.api.era.moves.HeldUse.told((net.minecraft.entity.mob.player.PlayerEntity) player);
            }
            return;
        }
        if (channel.equals(lazuria.mods.bridge125.api.era.moves.GuestPace.CHANNEL)) {
            if (player == null) { // the bridge's own: how fast the host's effects let this client's player walk
                lazuria.mods.bridge125.api.era.moves.GuestPace.told(data);
            }
            return;
        }
        if (channel.equals(TileUpdates.CHANNEL)) {
            if (player == null) { // the bridge's own: a block entity's update packet from the host
                TileUpdates.received(connection, data);
            }
            return;
        }
        if (channel.equals(ModPackets.CHANNEL)) {
            ModPackets.received(data);
            return;
        }
        if (channel.equals(GuestEvents.CHANNEL)) {
            if (player == null) { // the bridge's own: a machine or a tool does something, on the host
                GuestEvents.received(data);
            }
            return;
        }
        if (channel.equals(NetworkFields.CHANNEL)) {
            if (player == null) { // the bridge's own: a block entity's fields from the host
                NetworkFields.received(data);
            }
            return;
        }
        BaseMod mod = player == null ? ModLoader.channel(channel) : null;
        Method receive = mod == null ? null : receiver(mod.getClass());
        if (receive != null) {
            receive.invoke(mod, build(receive.getParameterTypes()[0], channel, data));
        }
        MessageManager.getInstance().dispatchIncomingMessage((Connection) connection, channel, data);
    }

    /**
     * {@code hosting.description}: a block entity's Forge {@code getDescriptionPacket()} payload, or its update
     * packet or its mod's own packet on the bridge's channels ({@link TileUpdates}, {@link ModPackets}), or null.
     */
    public static Object[] description(Object blockEntity) throws Exception {
        Method describe;
        synchronized (DESCRIPTIONS) {
            Class<?> type = blockEntity.getClass();
            if (!DESCRIPTIONS.containsKey(type)) {
                Method found = null;
                for (Method m : type.getMethods()) {
                    found = m.getName().equals("getDescriptionPacket") && m.getParameterTypes().length == 0 ? m : found;
                }
                if (found != null) {
                    found.setAccessible(true);
                }
                DESCRIPTIONS.put(type, found);
            }
            describe = DESCRIPTIONS.get(type);
        }
        if (describe == null) {
            return NetworkFields.payload((net.minecraft.block.entity.BlockEntity) blockEntity);
        }
        Object packet = describe.invoke(blockEntity);
        return packet instanceof Packet && isPayload((Packet) packet) ? payload((Packet) packet)
                : ModPackets.owns(packet) ? ModPackets.payload(packet) : TileUpdates.payload(packet);
    }

    /** {@code hosting.connected}: Forge's connection handlers; on a guest, ModLoader's {@code serverConnect}. */
    public static void connected(Object connection, Object player) {
        if (player instanceof net.minecraft.entity.mob.player.PlayerEntity) {
            GuestKeys.joined((net.minecraft.entity.mob.player.PlayerEntity) player);
        }
        for (IConnectionHandler handler : MinecraftForge.connectionHandlers()) {
            handler.onConnect((Connection) connection);
            handler.onLogin((Connection) connection, null);
        }
        if (player == null) {
            for (BaseMod mod : Mods.LOADED) {
                mod.serverConnect(ModLoader.getMinecraftInstance().getNetworkHandler());
            }
        }
    }

    /** {@code hosting.disconnected}: Forge's connection handlers; on a guest, ModLoader's {@code serverDisconnect}. */
    public static void disconnected(Object connection, Object player, String reason) {
        try {
            for (IConnectionHandler handler : MinecraftForge.connectionHandlers()) {
                handler.onDisconnect((Connection) connection, reason, new Object[0]);
            }
            if (player == null) {
                for (BaseMod mod : Mods.LOADED) {
                    mod.serverDisconnect();
                }
            }
        } finally {
            // Some handlers unregister only their own channel. Even an empty entry keeps the guest alive.
            MessageManager.getInstance().removeConnection((Connection) connection);
            if (player instanceof net.minecraft.entity.mob.player.PlayerEntity) {
                GuestKeys.left((net.minecraft.entity.mob.player.PlayerEntity) player);
                lazuria.mods.bridge125.api.era.worlds.LeftWorlds.leftBy(player);
            }
        }
    }

    /** A custom payload packet's channel and data, as 1.2.5's packet keeps them (a string and a byte array). */
    static Object[] payload(Packet packet) {
        Object[] out = new Object[2];
        for (Field field : packet.getClass().getDeclaredFields()) {
            field.setAccessible(true);
            try {
                if (field.getType() == String.class) {
                    out[0] = field.get(packet);
                } else if (field.getType() == byte[].class) {
                    out[1] = field.get(packet);
                }
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        }
        out[1] = out[1] == null ? new byte[0] : out[1];
        return out;
    }

    /** A custom payload packet of that class holding the channel and data, its length set as 1.2.5's is. */
    private static Object build(Class<?> type, String channel, byte[] data) throws Exception {
        Object packet = type.getConstructor().newInstance();
        for (Field field : type.getDeclaredFields()) {
            field.setAccessible(true);
            if (field.getType() == String.class) {
                field.set(packet, channel);
            } else if (field.getType() == byte[].class) {
                field.set(packet, data);
            } else if (field.getType() == int.class) {
                field.setInt(packet, data.length);
            }
        }
        return packet;
    }

    /** The mod's {@code receiveCustomPacket} of the translated packet class; null when it has none (1.2.5's does nothing). */
    private static Method receiver(Class<?> type) {
        for (Method m : type.getMethods()) {
            if (m.getName().equals("receiveCustomPacket") && m.getParameterTypes().length == 1
                    && m.getParameterTypes()[0].getSimpleName().equals(PACKET)) {
                return m;
            }
        }
        return null;
    }
}
