package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.network.Connection;
import net.minecraft.network.packet.LoginPacket;

/** Told when the client connects to a server; single player makes no connection. */
public interface IConnectionHandler {
    void onConnect(Connection connection);

    void onLogin(Connection connection, LoginPacket login);

    void onDisconnect(Connection connection, String reason, Object[] args);
}
