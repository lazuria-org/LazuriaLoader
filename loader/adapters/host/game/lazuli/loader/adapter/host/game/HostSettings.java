package lazuli.loader.adapter.host.game;

import java.nio.file.Path;
import lazuli.loader.adapter.host.SpawnProtection;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.Environment;

/** The host settings ({@code lazuli.loader.host.*} properties or the loader config file). */
final class HostSettings {
    final String mode;
    final boolean join;
    final String bind;
    final int port;
    final int viewDistance;
    final int maxPlayers;
    final boolean broadcast;
    final boolean discover;
    final String motd;
    final String world;
    final long seed;
    final Path gameDir;
    final String trace;
    final int traceEvery;
    final String traceBox;
    final String script;
    /** Proof hook: a file the host writes its id tables to when it starts. */
    final String ids;
    /** Chunks' data sent on each of a guest's moves; the official server's 1 by default. */
    final int chunksPerMove;
    final int packet;
    final boolean pvp;
    final boolean spawnAnimals;
    final boolean spawnMonsters;
    final boolean allowNether;
    /** {@code allow-flight}: false kicks a guest that floats for 80 moves, as the official server does. */
    final boolean allowFlight;
    final boolean whiteList;
    /** {@code whitelist on|off} applies at once; the official server applies it at its next start. */
    final boolean whitelistLive;
    /** {@code host.spawn_protection}: the official server's spawn radius on a dedicated host; 0 on a LAN host. */
    final int spawnProtection;
    /** {@code host.show_riders}: other guests see who rides what; the official server never tells them. */
    final boolean showRiders;
    final boolean guestCommands;
    /** The built-in commands in a single-player world that is not hosted. */
    final boolean commands;
    final boolean unloadChunks;
    /**
     * {@code host.load_any_chunk}: a dedicated host loads any chunk the game asks for, as single player, instead
     * of answering a chunk no guest holds with the empty chunk; for a world-building run (the world kit), whose
     * terrain decoration reads chunks around the one it decorates.
     */
    final boolean loadAnyChunk;
    /** Block entities' changing fields reach guests ({@link BlockEntityFields}). */
    final boolean mirrorFields;
    /** Block entity classes (names, or a prefix ending in {@code *}) whose fields are not mirrored. */
    final String mirrorSkip;
    final String owners;
    /** Mod classes whose per-tick hook runs once, for the host's player only. */
    final String sideSplitOnce;
    /** A mixed tick hook is replayed for each guest with the world muted ({@link GuestReplay}). */
    final boolean sideSplitReplay;
    final String name;
    final int statsEvery;
    /** {@code online-mode}: names are checked with the session server, as the official server checks them. */
    final boolean onlineMode;
    /** Remote console (not in Beta): off unless {@code rcon.enabled}, and never without a password. */
    final boolean rcon;
    final int rconPort;
    final String rconPassword;
    final Diagnostics diagnostics;

    HostSettings(Environment env, Diagnostics diagnostics) {
        mode = env.property("host.mode", "off");
        join = env.property("host.join", "off").equals("on");
        String address = env.property("host.bind", "");
        bind = address.isEmpty() ? "0.0.0.0" : address;
        port = Integer.parseInt(env.property("host.port", "25565"));
        viewDistance = Math.max(3, Math.min(15, Integer.parseInt(env.property("host.view-distance", "10"))));
        maxPlayers = Integer.parseInt(env.property("host.max-players", "20"));
        broadcast = env.property("host.broadcast", "on").equals("on");
        discover = env.property("host.discover", "off").equals("on");
        motd = env.property("host.motd", "A lazuli-loader world");
        world = env.property("host.world", "world");
        seed = seed(env.property("host.seed", ""));
        gameDir = folder(env);
        trace = env.property("host.trace", "");
        traceEvery = Integer.parseInt(env.property("host.trace-every", "20"));
        traceBox = env.property("host.trace-box", "");
        script = env.property("host.script", "");
        ids = env.property("host.ids", "");
        chunksPerMove = Math.max(1, Integer.parseInt(env.property("host.chunks-per-move", "1")));
        packet = Integer.parseInt(env.property("host.packet", "209"));
        pvp = flag(env, "host.pvp", true);
        spawnAnimals = flag(env, "host.spawn-animals", true);
        spawnMonsters = flag(env, "host.spawn-monsters", true);
        allowNether = flag(env, "host.allow-nether", true);
        allowFlight = flag(env, "host.allow-flight", false);
        whiteList = flag(env, "host.white-list", false);
        whitelistLive = env.property("host.whitelist-live", "off").equals("on");
        try {
            spawnProtection = SpawnProtection.radius(mode, env.property("host.spawn-protection",
                    String.valueOf(SpawnProtection.VANILLA_RADIUS)));
        } catch (IllegalArgumentException error) {
            throw diagnostics.fatal("host.spawn-protection", env.property("host.spawn-protection", ""),
                    error.getMessage());
        }
        guestCommands = env.property("commands.guests", "off").equals("on");
        commands = env.property("commands.singleplayer", "off").equals("on");
        unloadChunks = env.property("host.unload-chunks", "on").equals("on");
        loadAnyChunk = env.property("host.load-any-chunk", "off").equals("on");
        mirrorFields = env.property("host.mirror-fields", "on").equals("on");
        showRiders = env.property("host.show-riders", "off").equals("on");
        mirrorSkip = env.property("host.mirror-skip", "");
        owners = env.property("commands.owners", "");
        sideSplitOnce = env.property("side-split.once", "");
        sideSplitReplay = env.property("side-split.replay", "on").equals("on");
        name = env.property("host.name", "Host");
        statsEvery = Integer.parseInt(env.property("host.stats-every", "1200"));
        onlineMode = flag(env, "host.online-mode", false);
        rcon = env.property("rcon.enabled", "off").equals("on");
        rconPort = Integer.parseInt(env.property("rcon.port", "25575"));
        rconPassword = env.property("rcon.password", "");
        this.diagnostics = diagnostics;
    }

    /**
     * Where a dedicated host keeps its files (the lists, {@code server.log}): the folder its
     * {@code server.properties} is read from, the game directory, as the official server keeps them
     * all in its folder (rule {@code files.one-folder}); else the game's directory.
     */
    private static Path folder(Environment env) {
        Environment active = lazuli.loader.core.config.ConfiguredEnvironment.active();
        if (active instanceof lazuli.loader.core.config.ConfiguredEnvironment
                && ((lazuli.loader.core.config.ConfiguredEnvironment) active).serverProperties() != null) {
            return ((lazuli.loader.core.config.ConfiguredEnvironment) active).serverProperties().folder();
        }
        return env.gameDir();
    }

    private static boolean flag(Environment env, String key, boolean fallback) {
        return Boolean.parseBoolean(env.property(key, String.valueOf(fallback)));
    }

    /** {@code level-seed} as the official server reads it: a number, else the text's hash; empty is random. */
    static long seed(String text) {
        if (text.isEmpty()) {
            return new java.util.Random().nextLong();
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException error) {
            return text.hashCode();
        }
    }

    boolean hosting() {
        return !mode.equals("off");
    }

    boolean dedicated() {
        return mode.equals("dedicated");
    }
}
