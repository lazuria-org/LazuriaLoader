package lazuria.multiplayer.game.server;

import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.modcode.GuestTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.world.World;

/** A world tick borrows a guest's view. Only an action also borrows the guest's identity. */
final class PlayerContext {
    private PlayerContext() {
    }

    static void run(Host host, GuestPlayer player, Runnable action, boolean worldTick) {
        Minecraft mc = host.mc;
        boolean previousBorrowed = host.borrowed;
        ClientPlayerEntity previous = mc.player;
        World previousWorld = mc.world;
        GuestPlayer previousContext = host.context;
        World from = player.world;
        net.minecraft.client.render.texture.TextureManager textures = mc.textureManager;
        net.minecraft.stat.PlayerStats stats = mc.stats;
        mc.player = player;
        mc.world = player.world;
        // a world is nobody's: the Aether's sun would go by the achievements of the guest that came first
        mc.stats = worldTick || player.guest == null || player.guest.stats == null ? stats : player.guest.stats;
        mc.textureManager = GuestTextures.forGuests(mc);
        host.borrowed = worldTick;
        host.context = player;
        Object previousActor = lazuria.multiplayer.modcode.PlayerCache.enter(worldTick ? null : player);
        int trips = lazuria.multiplayer.game.world.ChunkResidency.trips();
        boolean nested = player.inContext;
        player.inContext = true;
        try {
            action.run();
        } finally {
            lazuria.multiplayer.game.world.ChunkResidency.tripsEnd(trips);
            mc.player = previous;
            // A world tick stays in its world. An enclosing action follows its own player.
            mc.world = previousContext == null || previousBorrowed ? previousWorld : previousContext.world;
            mc.textureManager = textures;
            mc.stats = stats;
            host.borrowed = previousBorrowed;
            host.context = previousContext;
            lazuria.multiplayer.modcode.PlayerCache.enter(previousActor);
            player.inContext = nested;
            // Travel can have sent the respawn before a mod's call failed.
            if (!nested && player.world != from && player.guest.player == player) {
                host.realms.moved(player.guest, from);
            }
        }
    }
}
