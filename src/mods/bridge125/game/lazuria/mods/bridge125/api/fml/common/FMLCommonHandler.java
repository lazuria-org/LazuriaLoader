package lazuria.mods.bridge125.api.fml.common;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

/**
 * The part of Forge ModLoader's common handler the bridge carries: its logger and the tick handlers.
 * At each game tick while a world is open, each handler whose kinds meet {@code GAME} or the running {@code WORLD}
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

    /** The bridge's: a game tick with a world open starts or ends ({@code api/Callbacks.tickStart} and {@code tick}). */
    public void gameTick(boolean start, Object screen, Object world, boolean paused) {
        if (start && world != null && world == loading) {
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
        // A menu can pause the world while its own controls still take input.
        if (paused) {
            kinds.remove(TickType.WORLD);
        }
        tick(start, kinds, screen, world);
    }

    /** The bridge's: a world a host ticks beside the game's own starts or ends its tick; the game's tick is not its own. */
    public void worldTick(boolean start, Object world) {
        tick(start, EnumSet.of(TickType.WORLD), null, world);
    }

    private void tick(boolean start, EnumSet<TickType> kinds, Object screen, Object world) {
        Object[] data = {0.0f, screen, world};
        for (ITickHandler handler : ticks) {
            EnumSet<TickType> mine = common(handler, kinds);
            if (!mine.isEmpty() && start) {
                handler.tickStart(mine, data);
            } else if (!mine.isEmpty()) {
                handler.tickEnd(mine, data);
            }
        }
    }

    /** A dedicated host draws its frames on no screen, with no player: a handler that needs one is left out there. */
    private static final boolean SCREENLESS = "dedicated".equals(System.getProperty("lazuria.host.mode"));

    /**
     * The bridge's: a drawn frame starts or ends ({@code api/Callbacks.frame}), with a world open or not. Forestry
     * makes its mailbox's notice in its first one, and GraviSuite draws what its armor holds.
     */
    public void frame(boolean start, float partialTick, Object screen) {
        Object[] data = {partialTick, screen};
        for (ITickHandler handler : ticks) {
            EnumSet<TickType> mine = common(handler, EnumSet.of(TickType.RENDER, TickType.GUI));
            if (mine.isEmpty() || frameless.contains(handler)) {
                continue;
            }
            try {
                if (start) {
                    handler.tickStart(mine, data);
                } else {
                    handler.tickEnd(mine, data);
                }
            } catch (RuntimeException | LinkageError error) {
                if (!SCREENLESS) {
                    throw error;
                }
                frameless.add(handler);
                logger.info("1.2.5 bridge: " + handler.getLabel() + " draws no frame on this host: " + error);
            }
        }
    }

    private final java.util.Set<ITickHandler> frameless = new java.util.HashSet<>();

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

    /** The largest burn time the mods' {@code addFuel} give a stack. */
    public int fuelLookup(int id, int damage) {
        return lazuria.mods.bridge125.api.Mods.fuel(id, damage);
    }

    /** Names a block, an item or a stack in a language: Beta has en_US only, so only that one is kept. */
    public void addNameForObject(Object instance, String language, String name) {
        if ("en_US".equals(language)) {
            lazuria.mods.bridge125.api.ModLoader.addName(instance, name);
        }
    }
}
