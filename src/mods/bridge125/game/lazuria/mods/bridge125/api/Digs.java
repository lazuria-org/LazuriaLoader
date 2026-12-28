package lazuria.mods.bridge125.api;

import lazuria.mods.bridge125.api.era.CodeSources;
import lazuria.mods.bridge125.api.era.Harvest;
import lazuria.mods.bridge125.api.era.RandomTicks;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * How much of a block a tick of mining breaks where 1.2.5 has a part in it, for those that ask past Beta's own single
 * player: a jar-mod's Forge for Beta ({@code JarModForge}), and a Lazuria host reckoning a guest's dig. Each gets
 * {@link Harvest}'s answer for a 1.2.5 block, and for any block dug with a 1.2.5 mod's item: that Forge asks each tool
 * besides its class whether it suits the block, which 1.2.5's does not, so Forestry's bronze pickaxe took as long at
 * stone as a bare hand. For any other there is none.
 */
public final class Digs {
    private Digs() {
    }

    private static boolean ours(Block block, PlayerEntity player) {
        ItemStack held = RandomTicks.isEra125(block) ? null : player.inventory.getSelectedItem();
        return held == null ? RandomTicks.isEra125(block) : held.getItem() != null
                && CodeSources.translated(held.getItem().getClass());
    }

    /** A jar-mod's Forge asked of a 1.2.5 block or tool, the block having no override of its own; -1 for any other. */
    public static float jarModStrength(Block block, World world, PlayerEntity player, int x, int y, int z) {
        return ours(block, player) ? Harvest.blockStrengthSuper(block, world, player, x, y, z) : -1.0F;
    }

    public static float jarModStrength(Block block, PlayerEntity player, int metadata) {
        return ours(block, player) ? Harvest.strength(block, player, metadata) : -1.0F;
    }

    public static int jarModHarvest(Block block, PlayerEntity player, int metadata) {
        return !ours(block, player) ? -1 : Harvest.toolHarvests(block, player, metadata) ? 1 : 0;
    }

    /**
     * {@code hosting.mining-speed}: how much of a 1.2.5 block, or of any with a 1.2.5 tool, a guest mines in a tick, as
     * its own client reckons it; null for any other, which the host asks as the official server does.
     */
    public static Object forGuest(Object block, Object player, Object x, Object y, Object z) {
        return ours((Block) block, (PlayerEntity) player) ? Harvest.mined((Block) block, (PlayerEntity) player,
                (Integer) x, (Integer) y, (Integer) z) : null;
    }
}
