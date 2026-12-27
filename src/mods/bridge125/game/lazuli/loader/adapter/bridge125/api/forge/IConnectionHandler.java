package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.network.Connection;
import net.minecraft.network.packet.LoginPacket;

/** Told of a connection to or from a Lazuli host (on the host, each guest's); single player makes none. */
public interface IConnectionHandler {
    void onConnect(Connection connection);

    void onLogin(Connection connection, LoginPacket login);

    void onDisconnect(Connection connection, String reason, Object[] args);
}
