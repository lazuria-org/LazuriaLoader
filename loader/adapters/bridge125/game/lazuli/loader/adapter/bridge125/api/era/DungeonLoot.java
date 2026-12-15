package lazuli.loader.adapter.bridge125.api.era;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's dungeon loot list: Beta's own dungeon items with the weights Forge gives them, then the mods' items.
 * A mod that fills its own chest draws from it ({@code getRandomDungeonLoot}); Beta's dungeons pick their chests'
 * loot themselves, so a mod's item does not show up in them.
 */
public final class DungeonLoot {
    /** {stack, weight, least, most}. */
    private static final List<Object[]> LOOT = new ArrayList<>();

    static {
        add(new ItemStack(Item.SADDLE), 1.0F, 1, 1);
        add(new ItemStack(Item.IRON_INGOT), 1.0F, 1, 4);
        add(new ItemStack(Item.BREAD), 1.0F, 1, 1);
        add(new ItemStack(Item.WHEAT), 1.0F, 1, 4);
        add(new ItemStack(Item.GUNPOWDER), 1.0F, 1, 4);
        add(new ItemStack(Item.STRING), 1.0F, 1, 4);
        add(new ItemStack(Item.BUCKET), 1.0F, 1, 1);
        add(new ItemStack(Item.GOLDEN_APPLE), 0.01F, 1, 1);
        add(new ItemStack(Item.REDSTONE), 0.5F, 1, 4);
        add(new ItemStack(Item.RECORD_13), 0.05F, 1, 1);
        add(new ItemStack(Item.RECORD_CAT), 0.05F, 1, 1);
        add(new ItemStack(Item.DYE, 1, 3), 1.0F, 1, 1);
    }

    private DungeonLoot() {
    }

    public static synchronized void add(ItemStack stack, float weight, int least, int most) {
        LOOT.add(new Object[] {stack, weight, least, most});
    }

    /** Forge's {@code getRandomDungeonLoot(random)}: a stack picked by weight, of a count between its bounds. */
    public static synchronized ItemStack random(Random random) {
        float total = 0.0F;
        for (Object[] entry : LOOT) {
            total += (Float) entry[1];
        }
        float roll = random.nextFloat() * total;
        for (Object[] entry : LOOT) {
            float weight = (Float) entry[1];
            if (roll < weight) {
                ItemStack stack = ((ItemStack) entry[0]).copy();
                int least = (Integer) entry[2];
                stack.size = least + random.nextInt((Integer) entry[3] - least + 1);
                return stack;
            }
            roll -= weight;
        }
        return null;
    }
}
