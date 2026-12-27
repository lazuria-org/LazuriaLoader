package lazuli.loader.adapter.bridge125.api.forge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.Connection;

/**
 * Forge 1.2.5's custom payload channels, per connection. A mod registers its channels when told of a
 * connection ({@link IConnectionHandler}): a guest's connection to its Lazuli host, and on the host
 * each guest's; single player makes none. Beta has no custom payload packet, so the host's side
 * channel carries the payloads ({@code api/Channels}), which reach the channel's handlers here.
 */
public class MessageManager {
    private static final MessageManager INSTANCE = new MessageManager();
    private final Map<Connection, Map<String, List<IPacketHandler>>> channels = new IdentityHashMap<>();

    public static MessageManager getInstance() {
        return INSTANCE;
    }

    /** Adds the handler to the channel; a name over 16 characters is not a channel. */
    public synchronized boolean registerChannel(Connection connection, IPacketHandler handler, String channel) {
        if (channel == null || channel.isEmpty() || channel.length() > 16) {
            return false;
        }
        List<IPacketHandler> handlers = channels.computeIfAbsent(connection, c -> new HashMap<>())
                .computeIfAbsent(channel, c -> new ArrayList<>());
        if (!handlers.contains(handler)) {
            handlers.add(handler);
        }
        return true;
    }

    /** Removes the handler; whether the channel had it. */
    public synchronized boolean unregisterChannel(Connection connection, IPacketHandler handler, String channel) {
        Map<String, List<IPacketHandler>> open = channels.get(connection);
        List<IPacketHandler> handlers = open == null ? null : open.get(channel);
        boolean removed = handlers != null && handlers.remove(handler);
        if (handlers != null && handlers.isEmpty()) {
            open.remove(channel);
        }
        return removed;
    }

    /** Forgets the connection; the channels it had. */
    public synchronized String[] removeConnection(Connection connection) {
        Map<String, List<IPacketHandler>> open = channels.remove(connection);
        return open == null ? new String[0] : open.keySet().toArray(new String[0]);
    }

    /** Hands a payload to the channel's handlers on the connection, in registration order, as Forge does. */
    public void dispatchIncomingMessage(Connection connection, String channel, byte[] data) {
        List<IPacketHandler> handlers;
        synchronized (this) {
            Map<String, List<IPacketHandler>> open = channels.get(connection);
            List<IPacketHandler> found = open == null ? null : open.get(channel);
            handlers = found == null ? new ArrayList<>() : new ArrayList<>(found);
        }
        for (IPacketHandler handler : handlers) {
            handler.onPacketData(connection, channel, data);
        }
    }

    /** The channels registered on the connection. */
    public synchronized String[] getRegisteredChannels(Connection connection) {
        Map<String, List<IPacketHandler>> open = channels.get(connection);
        return open == null ? new String[0] : open.keySet().toArray(new String[0]);
    }
}
