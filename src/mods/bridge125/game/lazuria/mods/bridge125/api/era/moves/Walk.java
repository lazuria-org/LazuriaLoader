package lazuria.mods.bridge125.api.era.moves;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.era.Players;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * How a 1.2.5 mod's boots change a walk: the speed it gives its player on the ground and in the air, which Beta's
 * movement asks for here ({@code WalkSites}) in place of its own two numbers, and the count 1.2.5 keeps between two
 * jumps, by which a mod knows the tick a jump began (Thaumcraft's boots leap by it). A player no mod touched walks as
 * Beta's does.
 */
public final class Walk {
    /** What 1.2.5 waits between two jumps, and so what its count shows after the tick of one. */
    private static final int JUMPED = 10;
    private static final Map<PlayerEntity, Walk> WALKS = new WeakHashMap<>();
    private boolean stood;
    private int sinceJump;

    private Walk() {
    }

    /** What pushes the mob on the ground: Beta's number, or the one a mod gave this player. */
    public static float ground(float beta, MobEntity mob) {
        float[] speeds = mob instanceof PlayerEntity ? Players.knownSpeeds((PlayerEntity) mob) : null;
        return speeds == null ? beta : speeds[0];
    }

    /** What pushes it in the air. */
    public static float air(float beta, MobEntity mob) {
        float[] speeds = mob instanceof PlayerEntity ? Players.knownSpeeds((PlayerEntity) mob) : null;
        return speeds == null ? beta : speeds[1];
    }

    /** 1.2.5's {@code EntityLiving.jumpTicks}: 10 after the tick a jump began, then less while the key is down. */
    public static int jumpTicks(MobEntity mob) {
        Walk walk = mob instanceof PlayerEntity ? WALKS.get(mob) : null;
        return walk == null ? 0 : walk.sinceJump;
    }

    public static void jumpTicks(MobEntity mob, int ticks) {
        if (mob instanceof PlayerEntity) {
            WALKS.computeIfAbsent((PlayerEntity) mob, key -> new Walk()).sinceJump = ticks;
        }
    }

    /** Before the player's own tick. */
    static void before(PlayerEntity player) {
        if (player instanceof ClientPlayerEntity) {
            WALKS.computeIfAbsent(player, key -> new Walk()).stood = player.onGround;
        }
    }

    /** After it. */
    static void after(PlayerEntity player) {
        Walk walk = WALKS.get(player);
        if (walk != null && player instanceof ClientPlayerEntity) {
            boolean key = ((ClientPlayerEntity) player).input != null && ((ClientPlayerEntity) player).input.jumping;
            walk.sinceJump = !key ? 0 : walk.stood && !player.onGround && player.velocityY > 0 ? JUMPED
                    : Math.max(0, walk.sinceJump - 1);
        }
    }
}
