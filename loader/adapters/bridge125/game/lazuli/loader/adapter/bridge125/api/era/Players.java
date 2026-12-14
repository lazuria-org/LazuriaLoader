package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.entity.mob.player.PlayerEntity;

/** 1.2.5's player members Beta lacks. */
public final class Players {
    private Players() {
    }

    /** 1.2.5's {@code canPlayerEdit(x, y, z)}: true for any player and place, as on Beta, which has no such check. */
    public static boolean canUseItemOn(PlayerEntity player, int x, int y, int z) {
        return true;
    }

    public static boolean canUseItemOnSuper(PlayerEntity player, int x, int y, int z) {
        return true;
    }
}
