package lazuli.loader.adapter.modloader.server;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.List;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Registries;
import net.minecraft.network.packet.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;

/** ModLoaderMP's packet registration and fan-out. */
public final class Network {
    private Network() {
    }

    /** Registers packet 230 both ways and reads {@code banned-mods.txt}, creating it when missing. */
    public static void registerPacket(Class<?> packet, List<String> banned) {
        ServerAdapter.context().registries().register(Registries.Kind.PACKET, "modloader:ModLoaderMP", "both", 230,
                packet);
        File file = server().getFile("banned-mods.txt");
        try {
            if (!file.exists() && !file.createNewFile()) {
                throw new IOException("cannot create " + file);
            }
            banned.addAll(Files.readAllLines(file.toPath(), Charset.defaultCharset()));
        } catch (IOException error) {
            throw new LoaderException("modloader.banned-mods", error.toString(), error);
        }
    }

    public static void toAll(Packet packet) {
        if (packet == null) {
            return;
        }
        PlayerManager players = server().playerManager;
        for (int i = 0; i < players.players.size(); i++) {
            ((ServerPlayerEntity) players.players.get(i)).networkHandler.sendPacket(packet);
        }
    }

    public static void toOps(Packet packet) {
        PlayerManager players = server().playerManager;
        for (int i = 0; i < players.players.size(); i++) {
            ServerPlayerEntity player = (ServerPlayerEntity) players.players.get(i);
            if (players.isOp(player.name)) {
                player.networkHandler.sendPacket(packet);
            }
        }
    }

    private static MinecraftServer server() {
        return (MinecraftServer) ServerAdapter.server();
    }
}
