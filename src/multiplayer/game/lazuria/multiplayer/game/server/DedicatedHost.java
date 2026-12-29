package lazuria.multiplayer.game.server;

import java.awt.Canvas;
import java.io.PrintStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Session;
import net.minecraft.client.SurvivalInteractionManager;
import net.minecraft.util.crash.CrashReport;

/**
 * The dedicated host: the client game started the way {@code Minecraft.startMainThread} starts it
 * (the game as the target of a thread named "Minecraft main thread", its own {@code run()}: the real
 * init, the title screen, the frame loop), on a canvas that never gets a window. After a few title
 * ticks it opens the single-player world {@code host.world} (seed {@code host.seed} when new), which
 * the host then serves. It needs a null-GL LWJGL and sound off; the launch entry
 * {@code Launch host} starts it after the loader booted.
 *
 * <p>Once the world is open a tick is the official server's (rule {@code dedicated.server-tick}): the
 * world's tick, its lighting, then its entities, then the loader's tick (the host's). None of the client's own work
 * runs: no texture animation, particles, random display ticks, camera or world renderer, which would
 * draw from the world's generator and {@code Math.random()}. The client's own player stands for no
 * one and takes no part in the world (rule {@code dedicated.no-own-player}): it is out of the world's
 * lists and chunks before every tick, so nothing spawns, random-ticks or collides around it.
 */
public final class DedicatedHost extends Minecraft {
    private static final PrintStream OUT = System.out;
    /** When the host started, for the official server's "Done" line. */
    static final long STARTED = System.nanoTime();
    /** The official server's start region reaches this far from the spawn on each axis. */
    private static final int START_REGION = 196;
    /**
     * True during the game's tick. Between ticks (the frame loop) the world does not light itself: its
     * pending light updates wait for the next tick's lighting, as on the official server.
     */
    static boolean ticking;
    private final String worldName;
    private final long seed;
    private int titleTicks;
    /** Whether the world has been open: a host whose world closed hosts nothing and stops. */
    private boolean opened;
    private final java.util.Set<String> closed = new java.util.HashSet<>();

    private DedicatedHost(Canvas canvas, String worldName, long seed) {
        super(null, canvas, null, 854, 480, false);
        soundEngine = new SilentSound(this);
        this.worldName = worldName;
        this.seed = seed;
        startFabric(this);
    }

    /**
     * Fabric starts its mods from a call it writes into the game's constructor. A jar-mod's copy of the game
     * class (a classic pack's) replaces the class after that patch, so when several ecosystems share the game
     * (the resolver's id record is on) and Fabric has no game yet, the call is made here, where the
     * constructor ends. A single-ecosystem launch is unchanged.
     */
    private static void startFabric(Object game) {
        if (System.getProperty("lazuria.resolve.ids") == null) {
            return;
        }
        try {
            Object fabric = Class.forName("net.fabricmc.loader.api.FabricLoader").getMethod("getInstance").invoke(null);
            if (fabric.getClass().getMethod("getGameInstance").invoke(fabric) != null) {
                return;
            }
            java.io.File dir = ((java.nio.file.Path) fabric.getClass().getMethod("getGameDir").invoke(fabric)).toFile();
            Class.forName("net.fabricmc.loader.impl.game.minecraft.Hooks").getMethod("startClient", java.io.File.class,
                    Object.class).invoke(null, dir, game);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("cannot start Fabric's mods: " + error, error);
        }
    }

    /**
     * Leaves as the official server has them (rule {@code dedicated.solid-leaves}): solid, so snow the
     * weather lays settles on a tree. The client makes them see-through with fancy graphics, which the
     * world renderer applies when the world opens; a host draws nothing, so its graphics are fast.
     */
    private void solidLeaves() {
        options.fancyGraphics = false;
    }

    /**
     * A dedicated host has no screen: one that opens in the world (a pause or a mod's notice) would
     * pause single player, so it is closed, and named in the log.
     */
    @Override
    public void tick() {
        if (world != null) {
            opened = true;
        } else if (opened) {
            // a mod that takes a crash back to the title (rule dedicated.closed-world): nothing is hosted any more
            OUT.println("[host] crashed: the world closed; the host stops");
            OUT.flush();
            Runtime.getRuntime().halt(3);
        }
        ticking = true;
        try {
            if (world != null) {
                serverTick();
            } else {
                super.tick();
            }
        } finally {
            ticking = false;
        }
        if (world != null && screen != null) {
            // the death screen of the host's own player comes back every tick: named once
            if (closed.add(screen.getClass().getName())) {
                OUT.println("[host] closing screen " + screen.getClass().getName() + ": a dedicated host shows none");
            }
            openScreen(null);
        }
        if (world != null && ++titleTicks % 1200 == 0) {
            OUT.println("[host] world time " + world.getTime() + ", " + world.entities.size() + " entities, "
                    + world.players.size() + " players");
        }
        if (world == null && begun() && ++titleTicks == 20) {
            OUT.println("[host] opening world " + worldName);
            OUT.println("Preparing start region for level 0");
            interactionManager = new SurvivalInteractionManager(this);
            solidLeaves();
            startGame(worldName, worldName, seed);
            openScreen(null);
            if (world != null && worldRenderer != null) {
                world.removeEventListener(worldRenderer);
            }
            giveBackId(player);
        }
    }

    /**
     * Whether a world may open: with 1.2.5 mods beside a mod that ticks the game while it starts, only once the start
     * has ended and their blocks are there (rule {@code start.before-title}).
     */
    private static boolean begun() {
        return HostBridge.begun || System.getProperty("lazuria.start.before-title") == null;
    }

    /** Before a tick of the open world (this game): what the head of {@code Minecraft.tick}, never run here, starts. */
    private static final String TICK_START = "hosting.tick-start";

    /**
     * One tick of the open world, in the official server's order; then the loader's tick. The first,
     * which starts the host, ticks no world: the official server's first tick follows its start.
     */
    private void serverTick() {
        withdraw(world, player);
        lazuria.core.Hooks.fire(TICK_START, this);
        if (Host.running == null) {
            lazuria.core.Hooks.fire(lazuria.api.Lifecycle.CLIENT_TICK, this);
            return;
        }
        Host.running.sendTimes(Host.running.ticks + 1);
        // the official server's difficulty: easy with spawn-monsters on, else peaceful (rule dedicated.mob-settings)
        world.difficulty = Host.running.settings.spawnMonsters ? 1 : 0;
        world.setAllowedMobSpawns(world.difficulty > 0, true);
        boolean single = Host.running.settings.singleOrder;
        if (single) {
            world.tickEntities();
        }
        world.tick();
        while (world.doLightUpdates()) {
            // the official server lights the world after its tick, before the entities
        }
        if (!single) {
            world.tickEntities();
        }
        lazuria.multiplayer.game.modcode.ActingEffects.actAlone(this);
        lazuria.core.Hooks.fire(lazuria.api.Lifecycle.CLIENT_TICK, this);
        lastTickTime = System.currentTimeMillis();
    }

    /**
     * The official server's start region: the chunks of the 25 by 25 grid of points 16 blocks apart
     * around the spawn, in its order (rows along x), each one lit before the next (rule
     * {@code dedicated.server-tick}).
     */
    static void loadStartRegion(net.minecraft.world.World world) {
        net.minecraft.util.math.Vec3i spawn = world.getSpawnPoint();
        int side = 2 * START_REGION / 16 + 1;
        int done = 0;
        long told = System.currentTimeMillis();
        for (int dx = -START_REGION; dx <= START_REGION; dx += 16) {
            for (int dz = -START_REGION; dz <= START_REGION; dz += 16) {
                world.getChunkSource().loadChunk(spawn.x + dx >> 4, spawn.z + dz >> 4);
                while (world.doLightUpdates()) {
                    // lights the chunk just loaded, as the official server does before the next
                }
                done++;
                if (System.currentTimeMillis() - told > 1000) { // as the official server: a line a second
                    told = System.currentTimeMillis();
                    OUT.println("[host] Preparing spawn area: " + done * 100 / (side * side) + "%");
                }
            }
        }
    }

    /**
     * The client's own player took the next entity id, which the official server's first player gets:
     * it hands it back (and keeps an id no entity has), so ids number entities as the official's do.
     */
    private static void giveBackId(net.minecraft.entity.Entity player) {
        if (player != null && (Integer) lazuria.hooks.b173.Access.entity_next_id(null) == player.networkId + 1) {
            lazuria.hooks.b173.Access.entity_next_id_set(null, player.networkId);
            player.networkId = -1;
        }
    }

    /**
     * The official server's {@code spawn-animals} off: an animal or water mob dies at its own update, in
     * the world's entity loop, so one spawned in the loop (an egg's chicken) dies in that tick; it still
     * takes that update. Monsters die by themselves on the peaceful difficulty {@code spawn-monsters} off
     * gives (rule {@code dedicated.mob-settings}).
     */
    static void cull(HostSettings settings, net.minecraft.entity.Entity e) {
        if (settings.dedicated() && !settings.spawnAnimals && (e instanceof net.minecraft.entity.mob.animal.AnimalEntity
                || e instanceof net.minecraft.entity.mob.water.WaterMobEntity)) {
            e.remove();
        }
    }

    /** A world is about to save: true when the host saves it, or keeps it from saving now. */
    static boolean saving(Host host, net.minecraft.world.World world) {
        if (host != null && host.realms.other(world)) {
            host.realms.save(world);
            return true;
        }
        return host != null && host.realms.game.world == world && host.saving();
    }

    /** A save is over: the client's own player leaves the players it was lent again. */
    static void saved(Host host, Object world) {
        if (host != null && host.realms.game.world == world) {
            host.realms.game.saves.after(host.realms.game.world);
        }
        if (host != null && host.hidden != null && host.realms.game.world == world) {
            withdraw(host.realms.game.world, host.hidden);
        }
    }

    /** Takes the client's own player out of the world: its lists and the chunk that holds it. */
    static void withdraw(net.minecraft.world.World world, net.minecraft.entity.Entity player) {
        if (world == null || player == null) {
            return;
        }
        if (player.inChunk && player.world == world) {
            world.getChunkAt(player.chunkX, player.chunkZ).removeEntity(player);
            player.inChunk = false;
        }
        world.entities.remove(player);
        world.players.remove(player);
    }

    @Override
    public void handleCrash(CrashReport report) {
        OUT.println("[host] crashed: " + report.description);
        report.exception.printStackTrace(OUT);
        OUT.flush();
        Runtime.getRuntime().halt(3);
    }

    public static void main(String[] args) {
        OUT.println("[host] Starting minecraft server version Beta 1.7.3");
        lazuria.api.Environment env = lazuria.core.config.ConfiguredEnvironment.active();
        String address = env.property("host.bind", "");
        TakenPort.check(address.isEmpty() ? "0.0.0.0" : address, Integer.parseInt(env.property("host.port", "25565")));
        String world = env.property("host.world", "world");
        long seed = HostSettings.seed(env.property("host.seed", ""));
        Canvas canvas = new Canvas();
        canvas.setSize(854, 480);
        DedicatedHost game = new DedicatedHost(canvas, world, seed);
        game.session = new Session(env.property("host.name", "Host"), "-");
        Thread thread = new Thread(game, "Minecraft main thread");
        thread.setPriority(10);
        thread.setUncaughtExceptionHandler((failed, error) -> {
            OUT.println("[host] uncaught in " + failed.getName());
            error.printStackTrace(OUT);
            Runtime.getRuntime().halt(4);
        });
        thread.start();
        try {
            thread.join();
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
        OUT.println("[host] the game loop returned");
        Runtime.getRuntime().halt(0);
    }
}
