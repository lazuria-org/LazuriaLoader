package lazuria.multiplayer.game.joined;

import net.minecraft.client.entity.mob.player.LocalClientPlayerEntity;
import net.minecraft.entity.mob.MobEntity;

/**
 * A mod's creature on the head of a joined client's own player that changes how its carrier moves (rule {@code
 * entities.on-a-head}). The host thinks for every creature, but a guest moves itself: what the Aether's bunny does to the
 * fall and the leap of who carries it has to be done where the moves come from.
 */
public final class HeadMob {
    private HeadMob() {
    }

    /** Whether a creature is on a player's head: the game has none, so no official word tells of it. */
    public static boolean on(net.minecraft.entity.Entity e) {
        return e.vehicle instanceof net.minecraft.entity.mob.player.PlayerEntity
                && !(e instanceof net.minecraft.entity.mob.player.PlayerEntity);
    }

    /** The creature's tick begins on some client or host; {@code busy} is a field its code goes by, answered as it is to be. */
    public static boolean keeps(Object creature, boolean busy) {
        MobEntity mob = (MobEntity) creature;
        return busy || onOwnHead(mob);
    }

    /** Its own code for a creature on a head runs here; its roaming, which {@link #keeps} kept it from, is the host's. */
    public static boolean acts(Object creature, boolean busy) {
        MobEntity mob = (MobEntity) creature;
        if (onOwnHead(mob)) {
            mob.aiTick();
            return false;
        }
        return busy;
    }

    private static boolean onOwnHead(MobEntity mob) {
        return mob.world.isMultiplayer && mob.health > 0 && !mob.onGround && mob.vehicle instanceof LocalClientPlayerEntity
                && mob.vehicle.rider == mob;
    }
}
