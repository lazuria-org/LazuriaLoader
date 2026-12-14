package lazuli.loader.adapter.bridge125.api.era;

import net.minecraft.entity.mob.player.PlayerEntity;

/** 1.2.5's player members Beta lacks, and the game mode a player plays in. */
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

    /** 1.2.5's {@code WorldInfo.getGameType()}: survival (0), the one game mode Beta has. */
    public static int gameMode(net.minecraft.world.WorldData data) {
        return 0;
    }
}
