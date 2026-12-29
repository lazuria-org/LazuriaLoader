package lazuria.mods.bridge125.api.era.moves;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.era.MobEffects;
import lazuria.mods.bridge125.api.guests.GuestKeys;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * A guest's client moves its own player, and only the host knows all that speeds or slows it: a guest that looked at
 * another through Thaumcraft's mask of cruelty slowed it there, and it walked on at its full pace. The host tells the
 * client the two levels when they change, as 1.2.5's server tells of an effect, and each second while there are any,
 * for a client that has made its player anew.
 */
public final class GuestPace {
    /** The bridge's own message of a host: the levels of speed and slowness of the guest's player, a byte each. */
    public static final String CHANNEL = "Lazuria125Pace";
    private static final int AGAIN = 20;
    private static final int[] NONE = {0, 0};
    /** On a host what it last told each guest, on a guest what it was told. */
    private static final Map<PlayerEntity, int[]> TOLD = new WeakHashMap<>();

    private GuestPace() {
    }

    /** The levels a mob walks by: a joined client's own are its host's word. */
    public static int[] of(MobEntity mob) {
        if (!mob.world.isMultiplayer) {
            return MobEffects.paces(mob);
        }
        synchronized (TOLD) {
            return mob instanceof PlayerEntity ? TOLD.getOrDefault(mob, NONE) : NONE;
        }
    }

    /** On a host, after a player's effects ticked. */
    public static void tell(PlayerEntity player) {
        int[] now = MobEffects.paces(player);
        synchronized (TOLD) {
            int[] last = TOLD.getOrDefault(player, NONE);
            boolean any = now[0] != 0 || now[1] != 0;
            if (now[0] == last[0] && now[1] == last[1] && !(any && player.ticks % AGAIN == 0) || !GuestKeys.isGuest(player)) {
                return;
            }
            TOLD.put(player, now);
        }
        lazuria.core.Hooks.fire("hosting.payload-near", player, 0, 0, CHANNEL, new byte[] {(byte) now[0], (byte) now[1]});
    }

    /** On a guest: its host's word. */
    public static void told(byte[] data) {
        Minecraft game = ModLoader.getMinecraftInstance();
        if (game.player != null && data.length == NONE.length) {
            synchronized (TOLD) {
                TOLD.put(game.player, new int[] {data[0], data[1]});
            }
        }
    }
}
