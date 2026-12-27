package lazuria.mods.bridge125.api.era.drops;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.block.Block;
import net.minecraft.block.GlowstoneBlock;
import net.minecraft.block.GravelBlock;
import net.minecraft.block.OreBlock;
import net.minecraft.block.RedstoneOreBlock;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.WheatBlock;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * What a 1.2.5 mod that breaks one of Beta's blocks with a fortune gets (EE2's harvest ring and tools ask for one
 * themselves; Beta has no enchantment that gives it): 1.2.5's own rules for the blocks both versions have.
 */
public final class Fortune {
    /** Beta's own blocks a fortune changes in 1.2.5. */
    public static final List<Class<?>> BLOCKS = Arrays.asList(OreBlock.class, RedstoneOreBlock.class, GlowstoneBlock.class,
            GravelBlock.class, TallPlantBlock.class, WheatBlock.class);

    private Fortune() {
    }

    /** 1.2.5's {@code quantityDroppedWithBonus(fortune, random)} of a block Beta has. */
    public static int count(Block block, int metadata, int fortune, Random random) {
        int count = block.getBaseDropCount(random);
        if (fortune <= 0) {
            return count;
        } else if (block instanceof OreBlock && block.id != block.getDropItem(metadata, random)) {
            return count * Math.max(1, random.nextInt(fortune + 2));
        } else if (block instanceof RedstoneOreBlock) {
            return count + random.nextInt(fortune + 1);
        } else if (block instanceof GlowstoneBlock) {
            return Math.min(4, count + random.nextInt(fortune + 1));
        } else if (block instanceof TallPlantBlock) {
            return 1 + random.nextInt(fortune * 2 + 1);
        }
        return count;
    }

    /** 1.2.5's {@code idDropped(metadata, random, fortune)} of a block Beta has: gravel gives flint more often. */
    public static int item(Block block, int metadata, Random random, int fortune) {
        if (fortune > 0 && block instanceof GravelBlock) {
            return random.nextInt(Math.max(1, 10 - fortune * 3)) == 0 ? Item.FLINT.id : block.id;
        }
        return block.getDropItem(metadata, random);
    }

    /**
     * The seeds of a wheat crop, one chance in 15 per stage passed for each of 3 and the fortune: Beta throws them
     * itself as it drops the block, so its drop item alone lacks them, which is all a mod asking for the stacks got.
     */
    public static void seeds(Block block, World world, int metadata, int fortune, ArrayList<ItemStack> stacks) {
        if (block instanceof WheatBlock) {
            for (int i = 0; i < 3 + fortune; i++) {
                if (world.random.nextInt(15) <= metadata) {
                    stacks.add(new ItemStack(Item.WHEAT_SEEDS));
                }
            }
        }
    }
}
