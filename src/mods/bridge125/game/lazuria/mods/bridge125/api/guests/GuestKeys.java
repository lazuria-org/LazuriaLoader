package lazuria.mods.bridge125.api.guests;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * The keys each guest holds down, on its host. A 1.2.5 mod asks whether a player boosts, jumps or switches a mode, and
 * its client build looks at the one keyboard it has: on a host that is nobody's, whichever guest it asks about. The
 * guest's own client tells of its keys in the mod's message ({@link GuestActs#keys}); the answer for a guest is what it last
 * told (the mod's patch puts the question before the mod's own, {@code mods/patches/KeyQuestions}).
 */
public final class GuestKeys {
    /** {@code <player>}: this is a guest; {@code <player>/<channel>}: its keys there, a bit each. */
    private static final Map<String, Integer> HELD = new ConcurrentHashMap<>();

    private GuestKeys() {
    }

    /** A guest joined this host. */
    public static void joined(PlayerEntity player) {
        HELD.put(player.name, 0);
    }

    /** A guest left: its keys are up again. */
    public static void left(PlayerEntity player) {
        HELD.keySet().removeIf(key -> key.equals(player.name) || key.startsWith(player.name + "/"));
        GuestMotion.left(player);
    }

    public static boolean isGuest(PlayerEntity player) {
        return player != null && HELD.containsKey(player.name);
    }

    static void told(PlayerEntity player, String channel, int keys) {
        HELD.put(player.name + "/" + channel, keys);
    }

    /** 1 or 0 whether the guest holds the key of that bit; -1 for a player that is no guest here, whom the mod asks itself. */
    public static int held(PlayerEntity player, String channel, int bit) {
        return isGuest(player) ? HELD.getOrDefault(player.name + "/" + channel, 0) >> bit & 1 : -1;
    }
}
