package lazuli.loader.adapter.modloader.server;

import java.lang.reflect.Field;
import lazuli.loader.spi.LoaderException;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.server.network.handler.ServerPlayNetworkHandler;

/** The player behind a play network handler: its fifth declared field, as ModLoaderMP reads it. */
public final class Players {
    private static Field player;

    private Players() {
    }

    public static synchronized ServerPlayerEntity of(ServerPlayNetworkHandler handler) {
        try {
            if (player == null) {
                player = ServerPlayNetworkHandler.class.getDeclaredFields()[4];
                player.setAccessible(true);
            }
            return (ServerPlayerEntity) player.get(handler);
        } catch (IllegalAccessException error) {
            throw new LoaderException("modloader.player-field", error.toString(), error);
        }
    }
}
