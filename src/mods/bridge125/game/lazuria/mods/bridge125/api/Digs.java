package lazuria.mods.bridge125.api;

import lazuria.mods.bridge125.api.era.Harvest;
import lazuria.mods.bridge125.api.era.RandomTicks;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/**
 * How much of a 1.2.5 block a tick of mining breaks, for those that ask past Beta's own single player: a jar-mod's
 * Forge for Beta ({@code JarModForge}), and a Lazuria host reckoning a guest's dig. Each gets {@link Harvest}'s answer
 * for a 1.2.5 block, and none for any other.
 */
public final class Digs {
    private Digs() {
    }

    /** A jar-mod's Forge asked of a 1.2.5 block that has no override of its own; -1 for any other block. */
    public static float jarModStrength(Block block, World world, PlayerEntity player, int x, int y, int z) {
        return RandomTicks.isEra125(block) ? Harvest.blockStrengthSuper(block, world, player, x, y, z) : -1.0F;
    }

    public static float jarModStrength(Block block, PlayerEntity player, int metadata) {
        return RandomTicks.isEra125(block) ? Harvest.strength(block, player, metadata) : -1.0F;
    }

    public static int jarModHarvest(Block block, PlayerEntity player, int metadata) {
        return !RandomTicks.isEra125(block) ? -1 : Harvest.toolHarvests(block, player, metadata) ? 1 : 0;
    }

    /**
     * {@code hosting.mining-speed}: how much of a 1.2.5 block a guest mines in a tick, as the guest's own client
     * reckons it; null for any other block, which the host asks as the official server does.
     */
    public static Object forGuest(Object block, Object player, Object x, Object y, Object z) {
        return RandomTicks.isEra125((Block) block) ? Harvest.mined((Block) block, (PlayerEntity) player, (Integer) x,
                (Integer) y, (Integer) z) : null;
    }
}
