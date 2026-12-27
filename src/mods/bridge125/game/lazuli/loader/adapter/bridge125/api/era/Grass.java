package lazuli.loader.adapter.bridge125.api.era;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import lazuli.loader.adapter.bridge125.api.forge.IBonemealHandler;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's grass: the bonemeal handlers, the plants bonemeal grows on grass besides tall grass, and
 * the seeds tall grass drops. Beta's bonemeal and tall grass ask here while 1.2.5 mods are installed
 * ({@code BonemealSites}); until a mod adds a plant or a seed they answer exactly as Beta does, drawing
 * the same random numbers.
 */
public final class Grass {
    private static final List<IBonemealHandler> HANDLERS = new CopyOnWriteArrayList<>();
    /** {id, metadata, weight}: Forge's list starts with Beta's dandelion and rose, 2 to 1 as Beta picks them. */
    private static final List<int[]> PLANTS = new ArrayList<>();
    /** {id, weight}: Forge's list starts with Beta's seeds. */
    private static final List<int[]> SEEDS = new ArrayList<>();
    /** The mod plant the current flower pick chose, which the next flower placement sets. */
    private static int[] chosen;

    static {
        PLANTS.add(new int[] {Block.YELLOW_FLOWER.id, 0, 20});
        PLANTS.add(new int[] {Block.RED_FLOWER.id, 0, 10});
        SEEDS.add(new int[] {Item.WHEAT_SEEDS.id, 10});
    }

    private Grass() {
    }

    public static void registerBonemealHandler(IBonemealHandler handler) {
        HANDLERS.add(handler);
    }

    public static synchronized void addPlant(int id, int metadata, int weight) {
        PLANTS.add(new int[] {id, metadata, weight});
    }

    /** Forge's {@code addGrassSeed}: Beta's tall grass drops one item of no metadata, so other ones stop. */
    public static synchronized void addSeed(int id, int metadata, int quantity, int weight) {
        if (metadata != 0 || quantity != 1) {
            Vanilla.stop("grass seeds " + id + ":" + metadata + " x" + quantity + ", where Beta 1.7.3's tall grass"
                    + " drops one item of no metadata");
        }
        SEEDS.add(new int[] {id, weight});
    }

    /**
     * Beta's {@code DyeItem.useOn} asks first: bonemeal (dye 15) on a block goes to the handlers, and the
     * first that answers true uses one up. -1 leaves the use to Beta.
     */
    public static int bonemeal(Object dye, ItemStack stack, net.minecraft.entity.mob.player.PlayerEntity player,
            World world, int x, int y, int z, int face) {
        if (stack.getMetadata() != 15) {
            return -1;
        }
        int block = world.getBlock(x, y, z);
        for (IBonemealHandler handler : HANDLERS) {
            if (handler.onUseBonemeal(world, block, x, y, z)) {
                stack.size--;
                return 1;
            }
        }
        return -1;
    }

    /** Forge's {@code onUseBonemeal}: whether a handler used the bonemeal on the block. */
    public static boolean handled(World world, int block, int x, int y, int z) {
        for (IBonemealHandler handler : HANDLERS) {
            if (handler.onUseBonemeal(world, block, x, y, z)) {
                return true;
            }
        }
        return false;
    }

    /** Forge's {@code plantGrassPlant}: a plant of the list, Beta's flowers among them, picked by weight. */
    public static synchronized void plant(World world, int x, int y, int z) {
        int[] plant = pick(PLANTS, 2, world.random);
        world.setBlockWithMetadata(x, y, z, plant[0], plant[1]);
    }

    /**
     * Beta's flower pick ({@code random.nextInt(3)}: 0 a rose, else a dandelion) while bonemeal grows grass.
     * With mod plants, Forge's weighted pick: a mod plant is kept for {@link #flower} and answers a dandelion.
     */
    public static synchronized int flowerChoice(Random random, int bound) {
        if (PLANTS.size() == 2) {
            return random.nextInt(bound);
        }
        int[] pick = pick(PLANTS, 2, random);
        chosen = pick[0] == Block.YELLOW_FLOWER.id || pick[0] == Block.RED_FLOWER.id ? null : pick;
        return pick[0] == Block.RED_FLOWER.id ? 0 : 1;
    }

    /** Beta's flower placement: the mod plant {@link #flowerChoice} chose, else Beta's flower. */
    public static synchronized boolean flower(World world, int x, int y, int z, int id) {
        int[] plant = chosen;
        chosen = null;
        return plant == null ? world.setBlock(x, y, z, id) : world.setBlockWithMetadata(x, y, z, plant[0], plant[1]);
    }

    /** Beta's tall grass drops seeds 1 time in 8: the seed is Beta's, or with mod seeds Forge's weighted pick. */
    public static synchronized int seed(int beta, Random random) {
        return SEEDS.size() == 1 ? beta : pick(SEEDS, 1, random)[0];
    }

    private static int[] pick(List<int[]> items, int weightAt, Random random) {
        int total = 0;
        for (int[] item : items) {
            total += item[weightAt];
        }
        int roll = random.nextInt(total);
        for (int[] item : items) {
            roll -= item[weightAt];
            if (roll < 0) {
                return item;
            }
        }
        return items.get(items.size() - 1);
    }
}
