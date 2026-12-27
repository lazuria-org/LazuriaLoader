package lazuria.multiplayer.game.wire;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuria.api.Severity;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.network.packet.Packet;

/**
 * A mod's packet whose handling has a half for a client and one for a dedicated server ({@code @Environment}): a host
 * runs the client game, where Fabric keeps the client's half alone, so a guest's packet reaches code that takes the
 * receiver for the local player in a client's world (SDK's car asks its server for its state and fails the cast).
 * The server's half needs the server's classes, which the client game lacks. Such a packet is left, named once, and
 * the guest stays: the mod's client keeps what it drew before it asked.
 */
public final class ClientHalves {
    private static final Set<String> NAMED = ConcurrentHashMap.newKeySet();

    private ClientHalves() {
    }

    /** Whether the error is a mod packet's client half failing to take the host's guest for a local player. */
    public static boolean left(Host host, RuntimeException error) {
        StackTraceElement[] trace = error.getStackTrace();
        if (!(error instanceof ClassCastException) || trace.length == 0) {
            return false;
        }
        String name = trace[0].getClassName();
        try {
            Class<?> type = Class.forName(name, false, ClientHalves.class.getClassLoader());
            if (!Packet.class.isAssignableFrom(type) || !SideSplit.modClass(type)) {
                return false;
            }
        } catch (ClassNotFoundException | LinkageError unknown) {
            return false;
        }
        if (NAMED.add(name)) {
            host.settings.diagnostics.log(Severity.WARNING, "packets.client-half: " + name + "." + trace[0].getMethodName()
                    + " handles the packet for a client only; a guest's is left: " + error.getMessage());
        }
        return true;
    }
}
