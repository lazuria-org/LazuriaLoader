package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

/**
 * The part of Forge ModLoader's common handler the bridge carries: its logger and the tick handlers.
 * At each game tick while a world is open, each handler whose kinds meet {@code WORLD} and {@code GAME}
 * (and {@code WORLDGUI} while a screen is open) is started and ended with those of its kinds, and with
 * the data FML's client hands them: the partial tick (0), the open screen and the world. When a world
 * is set, the handlers of {@code WORLDLOAD} start with the world at its first tick, once the game
 * holds it, as FML's client loads it after setting it.
 */
public class FMLCommonHandler {
    private static final FMLCommonHandler INSTANCE = new FMLCommonHandler();
    private final Logger logger = Logger.getLogger("FML");
    private final List<ITickHandler> ticks = new CopyOnWriteArrayList<>();
    private volatile Object loading;

    public static FMLCommonHandler instance() {
        return INSTANCE;
    }

    public Logger getFMLLogger() {
        return logger;
    }

    public void registerTickHandler(ITickHandler handler) {
        ticks.add(handler);
    }

    private final List<IWorldGenerator> generators = new CopyOnWriteArrayList<>();

    /** A generator told of each chunk Beta populates, after the ModLoader mods' ({@link #generateWorld}). */
    public void registerWorldGenerator(IWorldGenerator generator) {
        generators.add(generator);
    }

    /**
     * The bridge's: Beta populated chunk {@code chunkX chunkZ} ({@code api/Callbacks.populate}). Each generator, in
     * registration order, with one random FML seeds from the world's seed and the chunk: two numbers of the seed,
     * each shifted right by 3, times the chunk's coordinates, mixed with the seed.
     */
    public void generateWorld(Object world, long seed, int chunkX, int chunkZ, Object generator, Object source) {
        if (generators.isEmpty()) {
            return;
        }
        java.util.Random random = new java.util.Random(seed);
        long xSeed = random.nextLong() >> 3;
        long zSeed = random.nextLong() >> 3;
        random.setSeed(xSeed * chunkX + zSeed * chunkZ ^ seed);
        for (IWorldGenerator each : generators) {
            each.generate(random, chunkX, chunkZ, world, generator, source);
        }
    }

    /** The bridge's: one game tick with a world open ({@code api/Callbacks.tick}). */
    public void gameTick(Object screen, Object world) {
        if (world != null && world == loading) {
            loading = null;
            for (ITickHandler handler : ticks) {
                EnumSet<TickType> mine = common(handler, EnumSet.of(TickType.WORLDLOAD));
                if (!mine.isEmpty()) {
                    handler.tickStart(mine, world);
                    handler.tickEnd(mine, world);
                }
            }
        }
        EnumSet<TickType> kinds = screen == null ? EnumSet.of(TickType.WORLD, TickType.GAME)
                : EnumSet.of(TickType.WORLD, TickType.GAME, TickType.WORLDGUI);
        Object[] data = {0.0f, screen, world};
        for (ITickHandler handler : ticks) {
            EnumSet<TickType> mine = common(handler, kinds);
            if (!mine.isEmpty()) {
                handler.tickStart(mine, data);
            }
        }
        for (ITickHandler handler : ticks) {
            EnumSet<TickType> mine = common(handler, kinds);
            if (!mine.isEmpty()) {
                handler.tickEnd(mine, data);
            }
        }
    }

    /** The bridge's: a world was set ({@code client.world-set}); it loads at its first tick. */
    public void worldLoaded(Object world) {
        loading = world;
    }

    private static EnumSet<TickType> common(ITickHandler handler, EnumSet<TickType> kinds) {
        EnumSet<TickType> mine = EnumSet.noneOf(TickType.class);
        mine.addAll(handler.ticks());
        mine.retainAll(kinds);
        return mine;
    }

    /** The burn time the mods' {@code addFuel} give a stack, the first nonzero one. */
    public int fuelLookup(int id, int damage) {
        return lazuli.loader.adapter.bridge125.api.ModLoader.addAllFuel(id, damage);
    }

    /** Names a block, an item or a stack in a language: Beta has en_US only, so only that one is kept. */
    public void addNameForObject(Object instance, String language, String name) {
        if ("en_US".equals(language)) {
            lazuli.loader.adapter.bridge125.api.ModLoader.addName(instance, name);
        }
    }
}
