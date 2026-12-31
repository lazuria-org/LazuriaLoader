package lazuria.multiplayer.game.server;

import java.nio.file.Path;
import lazuria.api.Diagnostics;
import lazuria.api.Environment;
import lazuria.multiplayer.game.modcode.GuestReplay;
import lazuria.multiplayer.game.proof.Proof;
import lazuria.multiplayer.game.world.BlockEntityFields;
import lazuria.multiplayer.rules.SpawnProtection;

/** The host settings ({@code lazuria.host.*} properties or the loader config file). */
public final class HostSettings {
    final String mode;
    final boolean join;
    public final String bind;
    final int port;
    public final int viewDistance;
    public final boolean protectMachineContents;
    final int maxPlayers;
    final boolean broadcast;
    public final boolean discover;
    final String motd;
    final String world;
    final long seed;
    public final Path gameDir;
    public final String trace;
    public final int traceEvery;
    public final String traceBox;
    public final String script;
    /**
     * Proof hook ({@code host.tick-order=single}): a dedicated host ticks its entities before its world, as single
     * player does, so a play compares with single player's trace at the very tick. Served to nobody else.
     */
    final boolean singleOrder;
    /** Proof hook: a {@code Runnable} class of a test, run at the end of each of this client's or host's ticks. */
    public final String driver;
    /** Proof hook: a file the host writes its id tables to when it starts. */
    public final String ids;
    /** Chunks' data sent on each of a guest's moves; the official server's 1 by default. */
    public final int chunksPerMove;
    public final int packet;
    public final boolean pvp;
    final boolean spawnAnimals;
    final boolean spawnMonsters;
    public final boolean allowNether;
    /** {@code allow-flight}: false kicks a guest that floats for 80 moves, as the official server does. */
    public final boolean allowFlight;
    final boolean whiteList;
    /** {@code whitelist on|off} applies at once; the official server applies it at its next start. */
    final boolean whitelistLive;
    /** {@code host.spawn_protection}: the official server's spawn radius on a dedicated host; 0 on a LAN host. */
    public final int spawnProtection;
    /** {@code host.show_riders}: other guests see who rides what; the official server never tells them. */
    public final boolean showRiders;
    public final boolean guestCommands;
    /** The built-in commands in a single-player world that is not hosted. */
    final boolean commands;
    public final boolean unloadChunks;
    /**
     * {@code host.load_any_chunk}: a dedicated host loads any chunk the game asks for, as single player, instead
     * of answering a chunk no guest holds with the empty chunk; for a world-building run (the world kit), whose
     * terrain decoration reads chunks around the one it decorates.
     */
    public final boolean loadAnyChunk;
    /** Block entities' changing fields reach guests ({@link BlockEntityFields}). */
    final boolean mirrorFields;
    /** Block entity classes (names, or a prefix ending in {@code *}) whose fields are not mirrored. */
    public final String mirrorSkip;
    /** {@code host.guest_channels}: whose messages and packets a mod's own code takes from a guest. */
    public final java.util.Set<String> guestChannels;
    public final String owners;
    /** Mod classes whose per-tick hook runs once, for the host's player only. */
    public final String sideSplitOnce;
    /** A mixed tick hook is replayed for each guest with the world muted ({@link GuestReplay}). */
    public final boolean sideSplitReplay;
    final String name;
    final int statsEvery;
    /** Ticks from one save of the players and what is about them to the next. */
    final int autosaveEvery;
    /** {@code online-mode}: names are checked with the session server, as the official server checks them. */
    final boolean onlineMode, playerAuth, openRegistration, playerTls;
    /** Remote console (not in Beta): off unless {@code rcon.enabled}, and never without a password. */
    public final boolean rcon;
    public final int rconPort;
    public final String rconPassword;
    public final Diagnostics diagnostics;

    public final boolean modded;
    public final boolean vanilla;
    public final java.util.List<String> modFiles;

    HostSettings(lazuria.api.AdapterContext context) {
        Environment env = context.environment();
        diagnostics = context.diagnostics();
        modded = lazuria.multiplayer.rules.ClickEffects.withMods(context.archives());
        mode = env.property("host.mode", "off");
        java.util.List<String> mods = new java.util.ArrayList<>();
        boolean compatible = true;
        for (lazuria.api.Archive archive : context.archives()) {
            if (archive.origin() == lazuria.api.Archive.Origin.DERIVED) continue;
            mods.add(archive.fileName());
            if (!archive.has("dev/boron/Boron.class") && !archive.has("lazuria/multiplayer/HostAdapter.class")) {
                compatible = false;
            }
        }
        modFiles = java.util.Collections.unmodifiableList(mods);
        String policy = env.property("host.allow-vanilla", "off");
        boolean stock = compatible && !env.property("ids.extend", "off").equals("on");
        vanilla = dedicated() && (policy.equals("on") || policy.equals("auto") && stock);
        if (dedicated() && policy.equals("auto")) {
            System.out.println("[host] " + (stock ? "Stock Beta clients allowed." : "Modded client required. Run modlist for details."));
        }
        if (vanilla && !stock) {
            throw new IllegalArgumentException("host.allow_vanilla requires a stock world, no wide IDs and only optional Boron: " + mods);
        }
        join = env.property("host.join", "off").equals("on");
        String address = env.property("host.bind", "");
        bind = address.isEmpty() ? "0.0.0.0" : address;
        port = Integer.parseInt(env.property("host.port", "25565"));
        viewDistance = Math.max(3, Math.min(15, Integer.parseInt(env.property("host.view-distance", "10"))));
        maxPlayers = Integer.parseInt(env.property("host.max-players", "20"));
        broadcast = env.property("host.broadcast", "on").equals("on");
        discover = env.property("host.discover", "off").equals("on");
        motd = env.property("host.motd", "A lazuria-loader world");
        world = env.property("host.world", "world");
        seed = seed(env.property("host.seed", ""));
        gameDir = folder(env);
        trace = env.property("host.trace", "");
        traceEvery = Integer.parseInt(env.property("host.trace-every", "20"));
        traceBox = env.property("host.trace-box", "");
        script = env.property("host.script", "");
        driver = env.property("host.driver", "");
        singleOrder = env.property("host.tick-order", "official").equals("single");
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
        guestChannels = new java.util.HashSet<>(java.util.Arrays.asList(env.property("host.guest-channels", "").trim()
                .split("\\s*,\\s*")));
        owners = env.property("commands.owners", "");
        sideSplitOnce = env.property("side-split.once", "");
        sideSplitReplay = env.property("side-split.replay", "on").equals("on");
        name = env.property("host.name", "Host");
        statsEvery = Integer.parseInt(env.property("host.stats-every", "1200"));
        autosaveEvery = Math.max(1, Integer.parseInt(env.property("host.autosave-every", "40")));
        onlineMode = flag(env, "host.online-mode", false);
        protectMachineContents = dedicated() && env.property("host.protect-machine-contents", "off").equals("on");
        playerAuth = dedicated() && env.property("host.player-auth", "off").equals("on");
        openRegistration = playerAuth && env.property("host.open-registration", "off").equals("on");
        boolean fromFile = dedicated() && env.property("host.network-from-properties", "off").equals("on");
        boolean tls = dedicated() && env.property("host.player-tls", "off").equals("on");
        if (fromFile && (!playerAuth || tls)) {
            throw new IllegalArgumentException("Use player_auth and omit player_tls with network_from_properties");
        }
        lazuria.launch.network.FriendsNetwork network = fromFile
                ? ((lazuria.core.config.ConfiguredEnvironment) lazuria.core.config.ConfiguredEnvironment.active()).friends
                : null;
        if (fromFile && (network == null || !bind.equals(network.bind))) {
            throw new IllegalArgumentException("No matching network binding for the dedicated host.");
        }
        playerTls = fromFile ? network.tls : tls;
        if (playerTls && !playerAuth) throw new IllegalArgumentException("TLS profile requires host.player_auth");
        if (dedicated() && !playerTls && (!java.nio.file.Files.notExists(gameDir.resolve("auth/server.p12"))
                || !java.nio.file.Files.notExists(gameDir.resolve("auth/acme.properties"))
                || !java.nio.file.Files.notExists(gameDir.resolve("auth/acme")))) {
            throw new IllegalArgumentException("Server TLS identity present. Enable "
                    + (fromFile ? "lazuria-network=tls" : "host.player_tls") + " before starting.");
        }
        if (fromFile && !playerTls) System.out.println("[host] " + network.message(port));
        if (playerAuth && onlineMode) throw new IllegalArgumentException("Set online-mode=false for Lazuria accounts");
        if (dedicated() && !playerAuth && !java.nio.file.Files.notExists(gameDir.resolve("auth/accounts.txt"))) {
            throw new IllegalArgumentException("Existing accounts require host.player_auth = true");
        }
        rcon = env.property("rcon.enabled", "off").equals("on");
        rconPort = Integer.parseInt(env.property("rcon.port", "25575"));
        rconPassword = env.property("rcon.password", "");
    }

    /**
     * Where a dedicated host keeps its files (the lists, {@code server.log}): the folder its
     * {@code server.properties} is read from, the game directory, as the official server keeps them
     * all in its folder (rule {@code files.one-folder}); else the game's directory.
     */
    private static Path folder(Environment env) {
        Environment active = lazuria.core.config.ConfiguredEnvironment.active();
        if (active instanceof lazuria.core.config.ConfiguredEnvironment
                && ((lazuria.core.config.ConfiguredEnvironment) active).serverProperties() != null) {
            return ((lazuria.core.config.ConfiguredEnvironment) active).serverProperties().folder();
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

    public boolean dedicated() {
        return mode.equals("dedicated");
    }
}
