package lazuria.mods.bridge125.api.era;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.mods.bridge125.api.era.digs.PackForge;
import net.minecraft.block.Block;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.AxeItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PickaxeItem;
import net.minecraft.item.ShovelItem;
import net.minecraft.item.ToolItem;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's tool classes and harvest levels on Beta: which tool class and level an item has
 * ({@code setToolClass}), which level of a class a block needs per metadata
 * ({@code setBlockHarvestLevel}), and the mining speed and harvest test built on them. Single
 * player's mining asks here while 1.2.5 mods are installed (the loader's {@code HarvestSites}).
 *
 * <p>Beta's own tools start with Forge's classes and levels: each pickaxe, shovel and axe is of its
 * class at its tier's level, and the blocks its Beta list mines fast need level 0 of that class.
 * The ores Beta guards by tier (obsidian, diamond, gold, iron, lapis, redstone) need that tier's
 * level without being added to the fast list, so Beta's blocks mine and drop as before.
 */
public final class Harvest {
    private static final Map<Integer, Object[]> TOOLS = new HashMap<>();
    private static final Map<String, Integer> LEVELS = new HashMap<>();
    private static final Set<String> EFFECTIVE = new HashSet<>();
    private static final Overrides HARDNESS = new Overrides("getHardness", int.class);
    private static final Overrides STRENGTH_AT = new Overrides("blockStrength", World.class, PlayerEntity.class,
            int.class, int.class, int.class);
    private static final Overrides STRENGTH = new Overrides("blockStrength", PlayerEntity.class, int.class);
    private static final Overrides CAN_HARVEST = new Overrides("canHarvestBlock", PlayerEntity.class, int.class);
    private static final Overrides ITEM_SPEED = new Overrides("getStrVsBlock", ItemStack.class, Block.class,
            int.class);
    private static final Map<Class<?>, Boolean> OWN_SPEED = new java.util.concurrent.ConcurrentHashMap<>();
    private static boolean vanilla;
    /** The game's own item classes: a method of theirs is a jar-mod's Forge's, no mod's override of 1.2.5's. */
    private static final java.util.List<Class<?>> GAMES = java.util.Arrays.asList(Item.class, ToolItem.class,
            PickaxeItem.class, ShovelItem.class, AxeItem.class, net.minecraft.item.SwordItem.class);

    private Harvest() {
    }

    public static void setToolClass(Item item, String toolClass, int level) {
        TOOLS.put(item.id, new Object[] {toolClass, level});
    }

    public static void setLevel(Block block, int metadata, String toolClass, int level) {
        vanilla();
        LEVELS.put(key(block.id, metadata, toolClass), level);
        EFFECTIVE.add(key(block.id, metadata, toolClass));
    }

    public static void removeEffectiveness(Block block, int metadata, String toolClass) {
        vanilla();
        EFFECTIVE.remove(key(block.id, metadata, toolClass));
    }

    private static String key(int block, int metadata, String toolClass) {
        return block + ":" + metadata + ":" + toolClass;
    }

    private static Object[] tool(int id, Block block) {
        Object[] tool = TOOLS.get(id);
        return tool == null && RandomTicks.isEra125(block) ? PackForge.tool(id) : tool;
    }

    /** Forge's {@code isToolEffective}: the stack's tool class is listed for the block and metadata. */
    public static boolean effective(ItemStack stack, Block block, int metadata) {
        vanilla();
        Object[] tool = stack == null ? null : tool(stack.id, block);
        return tool != null && (EFFECTIVE.contains(key(block.id, metadata, (String) tool[0]))
                || PackForge.effective(block.id, metadata, (String) tool[0]));
    }

    /**
     * Forge's {@code canHarvestBlock(block, player, metadata)}: a block that needs a level of the held
     * tool's class drops only for that level or above; else Beta's test decides.
     */
    public static boolean toolHarvests(Block block, PlayerEntity player, int metadata) {
        vanilla();
        ItemStack stack = player.inventory.getSelectedItem();
        Object[] tool = stack == null || block.material.isToolNotRequired() ? null : tool(stack.id, block);
        Integer needed = tool == null ? null : LEVELS.get(key(block.id, metadata, (String) tool[0]));
        needed = needed == null && tool != null ? PackForge.level(block.id, metadata, (String) tool[0]) : needed;
        return needed == null ? player.canMineBlock(block) : (Integer) tool[1] >= needed;
    }

    /** A block's {@code canHarvestBlock(player, metadata)}: its override, else Forge's default. */
    public static boolean canHarvest(PlayerEntity player, Block block, int metadata) {
        Method own = CAN_HARVEST.of(block);
        return own != null ? (Boolean) Overrides.call(own, block, player, metadata) : toolHarvests(block, player, metadata);
    }

    public static boolean canHarvest(Block block, PlayerEntity player, int metadata) {
        return canHarvest(player, block, metadata);
    }

    public static boolean canHarvestSuper(Block block, PlayerEntity player, int metadata) {
        return toolHarvests(block, player, metadata);
    }

    /** Forge's {@code getHardness(metadata)}: the block's override, else Beta's hardness. */
    public static float hardness(Block block, int metadata) {
        Method own = HARDNESS.of(block);
        return own != null ? (Float) Overrides.call(own, block, metadata) : block.miningTime;
    }

    public static float hardnessSuper(Block block, int metadata) {
        return block.miningTime;
    }

    /**
     * Forge's item {@code getStrVsBlock(stack, block, metadata)}: the item's override; a tool mines at its own
     * speed, its tier's unless its mod set another, where its class is effective; else Beta's speed for the block.
     */
    public static float itemSpeed(Item item, ItemStack stack, Block block, int metadata) {
        Method own = ITEM_SPEED.of(item);
        boolean games = own != null && GAMES.contains(own.getDeclaringClass()); // a pack's Forge has the method there
        return own != null && !(games && (RandomTicks.isEra125(block) || ItemProbes.isEra125(item)))
                ? (Float) Overrides.call(own, item, stack, block, metadata)
                : itemSpeedSuper(item, stack, block, metadata);
    }

    public static float itemSpeedSuper(Item item, ItemStack stack, Block block, int metadata) {
        if (item instanceof ToolItem && (effective(stack, block, metadata) || byMaterial(item, block))) {
            return Items.miningSpeed((ToolItem) item);
        }
        return item.getMiningSpeed(stack, block);
    }

    /** The blocks there were before 1.2.5 content was built: Beta's own, which keep Beta's tool lists. */
    private static Block[] beta;

    /** At {@code mod.init}, before the 1.2.5 constants and mods add blocks. */
    public static synchronized void betaBlocks() {
        beta = Block.BY_ID.clone();
    }

    /**
     * 1.2.5's pickaxe and axe speed: a pickaxe is fast on any stone or iron block, an axe on any
     * wooden one. Beta's tools only know their own block lists, so this holds for a block a 1.2.5 mod
     * or the 1.2.5 content adds, as it would in 1.2.5, and for each block a 1.2.5 mod's tool digs: IC2's
     * bronze axe took as long at a pack's log, which is no block of Beta's list, as a bare hand.
     */
    private static boolean byMaterial(Item item, Block block) {
        boolean era125 = ItemProbes.isEra125(item) || beta != null && (block.id >= beta.length || beta[block.id] != block);
        net.minecraft.block.material.Material material = block.material;
        return era125 && (item instanceof net.minecraft.item.PickaxeItem && (material
                == net.minecraft.block.material.Material.STONE || material == net.minecraft.block.material.Material.IRON)
                || item instanceof net.minecraft.item.AxeItem && material == net.minecraft.block.material.Material.WOOD);
    }

    /**
     * Forge's {@code getCurrentPlayerStrVsBlock(block, metadata)}: Beta's player speed (water, air)
     * with the held item's share of it taken from {@link #itemSpeed} and its efficiency enchantment
     * ({@link EnchantEffects#efficiency}).
     */
    public static float playerSpeed(PlayerEntity player, Block block, int metadata) {
        ItemStack stack = player.inventory.getSelectedItem();
        float speed = player.getMiningSpeed(block);
        if (stack == null) {
            return speed;
        }
        float beta = player.inventory.getMiningSpeed(block);
        float held = itemSpeed(stack.getItem(), stack, block, metadata) + EnchantEffects.efficiency(player, block,
                metadata);
        return beta == 0 ? speed : speed / beta * held;
    }

    /** Forge's {@code ForgeHooks.blockStrength}: the share of the block one tick of mining breaks. */
    public static float strength(Block block, PlayerEntity player, int metadata) {
        float hardness = hardness(block, metadata);
        if (hardness < 0) {
            return 0;
        }
        return canHarvest(player, block, metadata) ? playerSpeed(player, block, metadata) / hardness / 30
                : 1 / hardness / 100;
    }

    /** A block's {@code blockStrength(player, metadata)}: its override, else Forge's default. */
    public static float strength(PlayerEntity player, Block block, int metadata) {
        Method own = STRENGTH.of(block);
        return own != null ? (Float) Overrides.call(own, block, player, metadata) : strength(block, player, metadata);
    }

    public static float blockStrength(Block block, PlayerEntity player, int metadata) {
        return strength(player, block, metadata);
    }

    public static float blockStrengthSuper(Block block, PlayerEntity player, int metadata) {
        return strength(block, player, metadata);
    }

    /** A block's {@code blockStrength(world, player, x, y, z)}: its override, else by the metadata there. */
    public static float blockStrength(Block block, World world, PlayerEntity player, int x, int y, int z) {
        Method own = STRENGTH_AT.of(block);
        return own != null ? (Float) Overrides.call(own, block, world, player, x, y, z)
                : blockStrengthSuper(block, world, player, x, y, z);
    }

    public static float blockStrengthSuper(Block block, World world, PlayerEntity player, int x, int y, int z) {
        return strength(player, block, world.getBlockMetadata(x, y, z));
    }

    /**
     * Single player's mining speed at a place (Beta's {@code block.getMiningSpeed(player)}): a block
     * whose own class answers Beta's method keeps its answer, else Forge's {@code blockStrength}.
     */
    public static float mined(Block block, PlayerEntity player, int x, int y, int z) {
        return OWN_SPEED.computeIfAbsent(block.getClass(), Harvest::answersBeta) ? block.getMiningSpeed(player)
                : blockStrength(block, player.world, player, x, y, z);
    }

    /** Whether a class below Beta's {@code Block} declares Beta's {@code getMiningSpeed(player)}. */
    private static boolean answersBeta(Class<?> type) {
        for (Class<?> at = type; at != null && at != Block.class; at = at.getSuperclass()) {
            for (Method method : at.getDeclaredMethods()) {
                if (method.getReturnType() == float.class && method.getParameterTypes().length == 1
                        && method.getParameterTypes()[0] == PlayerEntity.class
                        && !java.lang.reflect.Modifier.isStatic(method.getModifiers())) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Forge's {@code ForgeHooks.toolClasses} ({@code true}) or {@code toolHarvestLevels}, which a mod reads
     * by reflection and casts to the {@code HashMap} it is in Forge: a live view in Forge's shape, item id to
     * {@code [tool class, level]}, and {@code [block id, metadata, tool class]} to the level.
     */
    public static HashMap<Object, Object> forgeView(boolean tools) {
        return new View(tools);
    }

    /** What the view shows is read from the tables each time; what a mod puts in it goes to them. */
    @SuppressWarnings("serial") // never written out
    private static final class View extends HashMap<Object, Object> {
        private final transient boolean tools;

        View(boolean tools) {
            this.tools = tools;
        }

        private Map<Object, Object> now() {
            vanilla();
            Map<Object, Object> now = new HashMap<>();
            synchronized (Harvest.class) {
                if (tools) {
                    for (Map.Entry<Integer, Object[]> e : TOOLS.entrySet()) {
                        now.put(e.getKey(), java.util.Arrays.asList(e.getValue()));
                    }
                } else {
                    for (Map.Entry<String, Integer> e : LEVELS.entrySet()) {
                        String[] key = e.getKey().split(":", 3);
                        now.put(java.util.Arrays.asList(Integer.valueOf(key[0]), Integer.valueOf(key[1]), key[2]),
                                e.getValue());
                    }
                }
            }
            return now;
        }

        @Override
        public Object get(Object key) {
            return now().get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            return now().containsKey(key);
        }

        @Override
        public Object put(Object key, Object value) {
            Object before = get(key);
            if (tools) {
                TOOLS.put((Integer) key, ((java.util.List<?>) value).toArray());
            } else {
                java.util.List<?> at = (java.util.List<?>) key;
                LEVELS.put(key((Integer) at.get(0), (Integer) at.get(1), (String) at.get(2)), (Integer) value);
            }
            return before;
        }

        @Override
        public Set<Map.Entry<Object, Object>> entrySet() {
            return now().entrySet();
        }

        @Override
        public Set<Object> keySet() {
            return now().keySet();
        }

        @Override
        public java.util.Collection<Object> values() {
            return now().values();
        }

        @Override
        public int size() {
            return now().size();
        }

        @Override
        public boolean isEmpty() {
            return now().isEmpty();
        }
    }

    /** Beta's tools with Forge's classes and levels, once, before the first question or change. */
    private static synchronized void vanilla() {
        if (vanilla) {
            return;
        }
        vanilla = true;
        for (Item item : Item.BY_ID) {
            String toolClass = item instanceof PickaxeItem ? "pickaxe" : item instanceof ShovelItem ? "shovel"
                    : item instanceof AxeItem ? "axe" : null;
            if (toolClass == null) {
                continue;
            }
            ToolItem tool = (ToolItem) item;
            if (!TOOLS.containsKey(item.id)) {
                setToolClass(item, toolClass, tool.tier.getLevel());
            }
            for (Block block : (Block[]) Access.tool_effective_blocks(tool)) {
                for (int metadata = 0; metadata < 16; metadata++) {
                    String key = key(block.id, metadata, toolClass);
                    EFFECTIVE.add(key);
                    LEVELS.putIfAbsent(key, 0);
                }
            }
        }
        Block[][] byLevel = {{Block.IRON_ORE, Block.IRON_BLOCK, Block.LAPIS_ORE, Block.LAPIS_BLOCK},
            {Block.GOLD_ORE, Block.GOLD_BLOCK, Block.DIAMOND_ORE, Block.DIAMOND_BLOCK, Block.REDSTONE_ORE,
                Block.LIT_REDSTONE_ORE}, {Block.OBSIDIAN}};
        for (int level = 1; level <= 3; level++) {
            for (Block block : byLevel[level - 1]) {
                for (int metadata = 0; metadata < 16; metadata++) { // Beta's speed: only its list mines fast
                    LEVELS.put(key(block.id, metadata, "pickaxe"), level);
                }
            }
        }
    }
}
