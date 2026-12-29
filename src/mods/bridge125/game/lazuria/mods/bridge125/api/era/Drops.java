package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Random;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.era.drops.Fortune;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's block drops on Beta: the stacks a block drops ({@code getBlockDropped}), how many
 * ({@code quantityDropped(metadata, fortune, random)}) and the removal by a player
 * ({@code removeBlockByPlayer}). A mod block's override is called; else Forge's default runs on
 * Beta's own members. Beta has no fortune, so the game asks with a fortune of 0; a mod may ask with
 * one ({@link Fortune}).
 */
public final class Drops {
    private static final Overrides DROPPED = new Overrides("getBlockDropped", World.class, int.class, int.class,
            int.class, int.class, int.class);
    private static final Overrides QUANTITY = new Overrides("quantityDropped", int.class, int.class, Random.class);
    private static final Overrides REMOVE = new Overrides("removeBlockByPlayer", World.class, PlayerEntity.class,
            int.class, int.class, int.class);

    private Drops() {
    }

    /** A block's {@code getBlockDropped(world, x, y, z, metadata, fortune)}: its override, else Forge's default. */
    @SuppressWarnings("unchecked")
    public static ArrayList<ItemStack> dropped(Block block, World world, int x, int y, int z, int metadata,
            int fortune) {
        Method own = DROPPED.of(block);
        if (own == null) {
            return droppedSuper(block, world, x, y, z, metadata, fortune);
        }
        ArrayList<ItemStack> stacks = (ArrayList<ItemStack>) Overrides.call(own, block, world, x, y, z, metadata,
                fortune);
        // A missing tile can leave a block with nothing to return. Breakers iterate the answer unconditionally.
        return stacks == null ? new ArrayList<>() : stacks;
    }

    /** Forge's default: {@code quantityDropped} stacks of Beta's drop item and drop metadata. */
    public static ArrayList<ItemStack> droppedSuper(Block block, World world, int x, int y, int z, int metadata,
            int fortune) {
        ArrayList<ItemStack> stacks = new ArrayList<>();
        int count = quantity(block, metadata, fortune, world.random);
        for (int i = 0; i < count; i++) {
            int id = block.getDropItem(metadata, world.random);
            if (id > 0) {
                stacks.add(new ItemStack(id, 1, block.getDropItemMetadata(metadata)));
            }
        }
        Fortune.seeds(block, world, metadata, fortune, stacks);
        return stacks;
    }

    /** A block's {@code quantityDropped(metadata, fortune, random)}: its override, else Beta's count. */
    public static int quantity(Block block, int metadata, int fortune, Random random) {
        Method own = QUANTITY.of(block);
        return own != null ? (Integer) Overrides.call(own, block, metadata, fortune, random)
                : Fortune.count(block, metadata, fortune, random);
    }

    public static int quantitySuper(Block block, int metadata, int fortune, Random random) {
        return Fortune.count(block, metadata, fortune, random);
    }

    /**
     * Beta's {@code dropItems(world, x, y, z, metadata, chance)} on a mod block that answers
     * {@code getBlockDropped} or {@code quantityDropped}: each stack it drops, each with the chance,
     * on the world that owns the blocks (a multiplayer client's world drops nothing).
     */
    public static void dropAll(Block block, World world, int x, int y, int z, int metadata, float chance) {
        dropAll(block, world, x, y, z, metadata, chance, 0);
    }

    static void dropAll(Block block, World world, int x, int y, int z, int metadata, float chance, int fortune) {
        if (world.isMultiplayer) {
            return;
        }
        for (ItemStack stack : dropped(block, world, x, y, z, metadata, fortune)) {
            if (world.random.nextFloat() <= chance) {
                block.dropItem(world, x, y, z, stack);
            }
        }
    }

    /** Whether the block answers for a fortune: a 1.2.5 mod's that gives its stacks, or Beta's that 1.2.5's rules name. */
    static boolean rolls(Block block) {
        return DROPPED.of(block) != null || QUANTITY.of(block) != null || Fortune.BLOCKS.contains(block.getClass());
    }

    /**
     * Single player's removal of a mined block (Beta's {@code world.setBlock(x, y, z, 0)}). The held item's
     * Forge {@code onBlockStartBreak(stack, x, y, z, player)} is asked first: true keeps the block, as Forge
     * stops the break there (Beta has played the break's particles and sound by then). Beta's shears shear a mod
     * block that is shearable ({@link Shears}).
     */
    public static boolean removed(World world, int x, int y, int z, int id) {
        Block block = Block.BY_ID[world.getBlock(x, y, z)];
        PlayerEntity player = ModLoader.getMinecraftInstance().player;
        if (block == null || id != 0 || player == null) {
            return world.setBlock(x, y, z, id);
        }
        ItemStack held = player.getItemInHand();
        kept = null;
        Method start = held == null || held.getItem() == null ? null : START_BREAK.of(held.getItem());
        if (start != null && (Boolean) Overrides.call(start, held.getItem(), held, x, y, z, player)) {
            kept = held;
            return false;
        }
        Shears.started(held, block, world, player, x, y, z);
        return removeByPlayer(block, world, player, x, y, z);
    }

    /** The item that kept its block to itself: the break ended there. */
    private static ItemStack kept;

    /**
     * Beta wears the tool of a break whether or not the block went; Forge's break has ended by then when the item kept the
     * block. Thaumcraft's pickaxe of the core, which digs and wears by itself, wore twice.
     */
    public static void wears(ItemStack held, int id, int x, int y, int z, PlayerEntity player) {
        boolean ended = held == kept;
        kept = null;
        if (!ended) {
            held.mineBlock(id, x, y, z, player);
        }
    }

    private static final Overrides START_BREAK = new Overrides("onBlockStartBreak", ItemStack.class, int.class,
            int.class, int.class, PlayerEntity.class);

    /** A block's {@code removeBlockByPlayer(world, player, x, y, z)}: its override, else the block is set to air. */
    public static boolean removeByPlayer(Block block, World world, PlayerEntity player, int x, int y, int z) {
        Method own = REMOVE.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, world, player, x, y, z)
                : removeByPlayerSuper(block, world, player, x, y, z);
    }

    public static boolean removeByPlayerSuper(Block block, World world, PlayerEntity player, int x, int y, int z) {
        return world.setBlock(x, y, z, 0);
    }
}
