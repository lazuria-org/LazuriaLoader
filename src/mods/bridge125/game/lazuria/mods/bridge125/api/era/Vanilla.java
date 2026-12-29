package lazuria.mods.bridge125.api.era;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.api.Registries;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/**
 * The 1.2.5-only blocks, items and other constants the mods read, built out of the player's 1.2.5
 * JAR by their holder classes (the loader's {@code Content125}). They are built before the first mod
 * loads, so their 1.2.5 ids are taken before a mod picks one. A block or item draws from the 1.2.5
 * terrain or item sheet and is named from the 1.2.5 language file, both read from the same JAR; it
 * is recorded in the registry facade, owned {@code bridge-1.2.5:minecraft-1.2.5}. With several ecosystems a
 * constant built over another mod's block or item takes a free number instead ({@link Displaced}).
 */
public final class Vanilla {
    public static final String OWNER = "bridge-1.2.5:minecraft-1.2.5";
    private static final String FILES = "/lazuria/bridge125/v125/";
    private static Registries registries;
    private static boolean named;
    /** The tables before the holder building now, with several ecosystems ({@link Displaced}). */
    private static Displaced building;

    private Vanilla() {
    }

    /**
     * {@code mod.init}, before the mods: builds each holder's constant ({@code get()}), in the order given. A
     * constant built of what Beta lacks stays unbuilt, and stops the game when a mod reads it.
     */
    public static void build(List<String> holders, Registries registries) throws ReflectiveOperationException {
        Vanilla.registries = registries;
        Harvest.betaBlocks();
        Menus.betaItems();
        for (String holder : holders) {
            Class<?> type = Class.forName(holder.replace('/', '.'), true, Vanilla.class.getClassLoader());
            try {
                building = Displaced.before(true);
                type.getMethod("get").invoke(null);
            } catch (java.lang.reflect.InvocationTargetException error) {
                if (!(error.getCause() instanceof Stop)) {
                    throw error;
                }
                // built on Beta only up to what it lacks: left unbuilt, a mod's read of it stops the game then;
                // a 1.2.5-only biome stands as a biome Beta's worlds never hold (Biomes.absent)
                ModLoader.getLogger().info("1.2.5 bridge: left unbuilt: " + holder + ": " + error.getCause().getMessage());
                if (net.minecraft.world.biome.Biome.class.isAssignableFrom(type.getMethod("get").getReturnType())) {
                    java.lang.reflect.Field built = type.getDeclaredField("built");
                    built.setAccessible(true);
                    built.set(null, Biomes.absent(holder.substring(holder.lastIndexOf('$') + 1)));
                }
            } finally {
                building = null;
            }
        }
    }

    /**
     * A constant 1.2.5 adds to an enum both versions share (its sleep result {@code NOT_SAFE}), as its holder builds
     * it: the enum's constructor of a name and a number is private to the enum, so it runs through the JVM's own
     * accessor ({@link #newEnum}).
     */
    public static Object enumConstant(Class<?> type, String name, int ordinal) {
        try {
            return newConstant(type, name, ordinal, new Class<?>[0]);
        } catch (NoSuchMethodException error) {
            throw new IllegalStateException("1.2.5 bridge: the constant " + name + " of " + type, error);
        }
    }

    /**
     * An enum constant with fields of its own. The game's constructor takes the name, the number and the fields; a
     * jar-mod's copy made from decompiled source (Paxels for Aether's tool tiers) takes the name and the number twice.
     */
    static Object newConstant(Class<?> type, String name, int ordinal, Class<?>[] types, Object... fields)
            throws NoSuchMethodException {
        java.util.List<Class<?>> takes = new java.util.ArrayList<>(java.util.Arrays.asList(types));
        java.util.List<Object> gives = new java.util.ArrayList<>(java.util.Arrays.asList(fields));
        for (int times = 1; ; times++) {
            takes.addAll(0, java.util.Arrays.asList(String.class, int.class));
            gives.addAll(0, java.util.Arrays.asList(name, ordinal));
            try {
                return newEnum(type.getDeclaredConstructor(takes.toArray(new Class<?>[0])), gives.toArray());
            } catch (NoSuchMethodException other) {
                if (times == 2) {
                    throw other;
                }
            }
        }
    }

    /**
     * An enum constant built by its own constructor through the JVM's accessor, as Forge's enum helper builds one.
     * Java 9 and later have no such accessor outside {@code java.base}; there the constructor runs as a method
     * handle with the enum's private access, which builds enum constants as well.
     */
    static Object newEnum(java.lang.reflect.Constructor<?> make, Object... args) {
        try {
            make.setAccessible(true);
            java.lang.reflect.Method privateLookup = privateLookup();
            if (privateLookup != null) {
                java.lang.invoke.MethodHandles.Lookup lookup = (java.lang.invoke.MethodHandles.Lookup) privateLookup
                        .invoke(null, make.getDeclaringClass(), java.lang.invoke.MethodHandles.lookup());
                return lookup.unreflectConstructor(make).invokeWithArguments(args);
            }
            Object factory = Class.forName("sun.reflect.ReflectionFactory").getMethod("getReflectionFactory")
                    .invoke(null);
            Object accessor = factory.getClass().getMethod("newConstructorAccessor", java.lang.reflect.Constructor.class)
                    .invoke(factory, make);
            return Class.forName("sun.reflect.ConstructorAccessor").getMethod("newInstance", Object[].class)
                    .invoke(accessor, (Object) args);
        } catch (Error | RuntimeException error) {
            throw error;
        } catch (Throwable error) {
            throw new IllegalStateException("1.2.5 bridge: the enum constant " + args[0], error);
        }
    }

    /** {@code MethodHandles.privateLookupIn}, on Java 9 and later; null on Java 8, whose accessor builds the constant. */
    private static java.lang.reflect.Method privateLookup() {
        try {
            return java.lang.invoke.MethodHandles.class.getMethod("privateLookupIn", Class.class,
                    java.lang.invoke.MethodHandles.Lookup.class);
        } catch (NoSuchMethodException error) {
            return null;
        }
    }

    /**
     * Where a class translated from the 1.2.5 JAR uses what Beta lacks (the loader's {@code Stops125}): the
     * game stops, naming it.
     */
    public static void stop(String what) {
        throw new Stop("1.2.5 bridge: " + what);
    }

    /** The stop of {@link #stop}. */
    static final class Stop extends IllegalStateException {
        private static final long serialVersionUID = 1L;

        Stop(String message) {
            super(message);
        }
    }

    /**
     * A class translated from the 1.2.5 JAR, by its intermediary name: it sits in the game's own
     * package (the package of Beta's {@code Block}).
     */
    public static Class<?> type(String intermediary) {
        String block = Block.class.getName();
        try {
            return Class.forName(block.substring(0, block.lastIndexOf('.') + 1) + intermediary, true,
                    Vanilla.class.getClassLoader());
        } catch (ClassNotFoundException error) {
            throw new IllegalStateException("1.2.5 bridge: the translated 1.2.5 class " + intermediary, error);
        }
    }

    private static final List<Object> BUILT = new java.util.ArrayList<>();
    private static final java.util.Map<Block, Item> BLOCK_ITEMS = new java.util.IdentityHashMap<>();

    /** The number of the block or item built here that 1.2.5 names so ({@code tile.fenceIron}), or 0. */
    public static int number(String name) {
        for (Object built : BUILT) {
            if (built instanceof Block && name.equals(((Block) built).getTranslationKey())) {
                return ((Block) built).id;
            } else if (built instanceof Item && name.equals(((Item) built).getTranslationKey())) {
                return ((Item) built).id;
            }
        }
        return 0;
    }

    /** The numbers of the blocks and items built here. */
    public static java.util.Set<Integer> numbers() {
        java.util.Set<Integer> numbers = new java.util.HashSet<>();
        for (Object built : BUILT) {
            if (built instanceof Block) {
                numbers.add(((Block) built).id);
            } else if (built instanceof Item) {
                numbers.add(((Item) built).id);
            }
        }
        return numbers;
    }

    /** Those of {@link #numbers} that no mod put its own block or item on. */
    public static java.util.Set<Integer> standing() {
        List<Object> blocks = new java.util.ArrayList<>(BUILT);
        blocks.removeIf(built -> !(built instanceof Block));
        List<Object> items = new java.util.ArrayList<>(BUILT);
        items.removeIf(built -> !(built instanceof Item));
        java.util.Set<Integer> numbers = lazuria.core.KeptOut.standing(blocks, b -> ((Block) b).id, id -> Block.BY_ID[id]);
        // A mod may give a block new behaviour by replacing it with a subclass. Stone brick that grows moss
        // still has the very same block item and name. A mod taking the number for its own block keeps it.
        BLOCK_ITEMS.forEach((built, item) -> {
            Block now = Block.BY_ID[built.id];
            if (now != built && built.getClass() != Block.class && built.getClass().isInstance(now)
                    && Item.BY_ID[built.id] == item && java.util.Objects.equals(built.getTranslationKey(), now.getTranslationKey())) {
                numbers.add(built.id);
            }
        });
        numbers.addAll(lazuria.core.KeptOut.standing(items, i -> ((Item) i).id, id -> Item.BY_ID[id]));
        return numbers;
    }

    /** Whether the block is of a class of 1.2.5's own that was built here (RedPower's stone brick is one). */
    static boolean ownKind(Block block) {
        Object game = Block.class.getProtectionDomain().getCodeSource();
        for (Object built : BUILT) {
            if (built.getClass().isInstance(block) && built.getClass() != Block.class
                    && !java.util.Objects.equals(game, built.getClass().getProtectionDomain().getCodeSource())) {
                return true;
            }
        }
        return false;
    }

    /** The sheet 1.2.5's own blocks draw from. */
    static final String TERRAIN = FILES + "terrain.png";

    /** A holder's constant, the first time it is built. */
    public static void created(Object constant) {
        BUILT.add(constant);
        names();
        if (building != null) {
            building.move(constant);
        }
        if (constant instanceof Block) {
            final Block block = (Block) constant;
            Textures.setBlock(block, FILES + "terrain.png");
            if (Item.BY_ID[block.id] == null) {
                Item.BY_ID[block.id] = new BlockItem(block.id - 256) {
                    @Override
                    public int getDisplayColor(int damage) { // green for a vine, as 1.2.5's own block items
                        return block.getColor(damage);
                    }
                };
                BLOCK_ITEMS.put(block, Item.BY_ID[block.id]);
            }
            record(Registries.Kind.BLOCK, block.id, block);
            RandomTicks.era125(block);
        } else if (constant instanceof Item) {
            Item item = (Item) constant;
            Textures.setItem(item, FILES + "items.png");
            record(Registries.Kind.ITEM, item.id, item);
        }
    }

    private static void record(Registries.Kind kind, int id, Object handle) {
        if (registries != null) {
            registries.register(kind, OWNER, handle.getClass().getName() + "#" + id, id, handle);
        }
    }

    /** The 1.2.5 language keys Beta's table lacks. */
    private static void names() {
        if (named) {
            return;
        }
        named = true;
        Properties table = ModLoader.translations();
        Properties era = new Properties();
        try (InputStream in = Vanilla.class.getResourceAsStream(FILES + "en_US.lang")) {
            if (in != null) {
                era.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (IOException error) {
            throw new IllegalStateException("1.2.5 bridge: the 1.2.5 language file", error);
        }
        for (String key : era.stringPropertyNames()) {
            if (!table.containsKey(key)) {
                table.setProperty(key, era.getProperty(key));
            }
        }
    }
}
