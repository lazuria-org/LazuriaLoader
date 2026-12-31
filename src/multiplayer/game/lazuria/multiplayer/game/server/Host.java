package lazuria.multiplayer.game.server;

import java.util.ArrayList;
import java.util.List;
import lazuria.api.Severity;
import lazuria.multiplayer.game.console.AccessLists;
import lazuria.multiplayer.game.console.HostConsole;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.guest.GuestActions;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.guest.ModActs;
import lazuria.multiplayer.game.modcode.GuestTextures;
import lazuria.multiplayer.game.modcode.NearestPlayer;
import lazuria.multiplayer.game.proof.Proof;
import lazuria.multiplayer.game.plugins.PluginAccess;
import lazuria.multiplayer.game.plugins.WorldEdits;
import lazuria.multiplayer.plugins.PluginRuntime;
import lazuria.multiplayer.game.wire.MessageRoute;
import lazuria.multiplayer.game.world.ChunkUnloader;
import lazuria.multiplayer.game.world.Weather;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * A single-player world served to guests. It starts when a single-player world is open and hosting
 * is on, and stops when that world closes. Each tick, after the game's own tick: new connections,
 * every guest's packets (each guest's errors kick that guest only), block, block entity and entity
 * changes, chunks, time and health.
 */
public final class Host {
    public static Host running;
    public final PluginRuntime plugins = new PluginRuntime(new PluginAccess(this));
    public final WorldEdits edits = new WorldEdits(this);
    public final Thread gameThread = Thread.currentThread();
    public final Minecraft mc;
    /** The home world: the one the host opened, where guests log in. The game may tick another ({@link Realms#game}). */
    public final World world;
    public final HostSettings settings;
    final List<Guest> guests = new ArrayList<>();
    public final Realms realms;
    public final HostStats stats = new HostStats(this);
    public final Logins logins = new Logins(this);
    public final ModActs acts = new ModActs(this);
    public final Conservation conservation = new Conservation(this);
    public final PlayerFiles files;
    public final AccessLists lists;
    public final PlayerAccounts accounts;
    public final HostConsole console;
    final String registry = Registry.snapshot();
    public final HostNet net;
    /**
     * Dedicated: the client's own player, which stands for no one. It stays out of the world's players
     * (mobs, sleep, the player list) and out of the entity tick: an official server has no such player,
     * and ticking, it picked up items, took hits and stood on plates where it was left at spawn.
     */
    public final Entity hidden;
    /** The guest whose action runs now; the game's player context points at it. */
    public GuestPlayer context;
    /** The first guest in another dimension lends the game a player for the whole world tick. */
    public boolean borrowed;
    final Autosave autosave = new Autosave(this);
    public final lazuria.multiplayer.modcode.TickFaults tickFaults = lazuria.multiplayer.game.modcode.ModTicks.forHost(this);
    /** {@code save-off}: the world does not save until {@code save-on}. */
    public boolean savingOff, restarting;
    /** While an RCON command runs: the lines it logs, for its reply. */
    public StringBuilder capture;
    public long ticks;
    /** Mod code the sync calls that throws: isolated per call, logged once ({@link lazuria.multiplayer.modcode.ModFaults}). */
    public final lazuria.multiplayer.modcode.ModFaults faults = new lazuria.multiplayer.modcode.ModFaults(this::log);
    /** StationAPI's and Glass Networking's messages to and from guests (rule net.mod-messages). */
    final MessageRoute messages = new MessageRoute(this);
    public final lazuria.multiplayer.modcode.ModFaults descriptions = new lazuria.multiplayer.modcode.ModFaults(this::log);
    private long stopAt = Long.MAX_VALUE;

    private Host(Minecraft mc, World world, HostSettings settings) throws java.io.IOException {
        this.mc = mc;
        this.world = world;
        this.settings = settings;
        this.hidden = settings.dedicated() ? mc.player : null;
        this.files = new PlayerFiles(world, settings);
        this.lists = new AccessLists(settings.gameDir, settings.whiteList, settings.whitelistLive);
        this.accounts = PlayerAccounts.open(this);
        this.console = new HostConsole(this);
        this.realms = new Realms(this);
        for (Object e : lazuria.multiplayer.rules.ListSnapshot.taken(world.entities)) {
            realms.home.entities.add((Entity) e);
        }
        Proof.ids(registry);
        if (settings.dedicated()) plugins.start(settings.gameDir, lazuria.core.Hooks.injected("guard.block"));
        try {
            this.net = settings.hosting() ? new HostNet(this) : null;
        } catch (java.io.IOException failure) {
            plugins.close();
            throw failure;
        }
        OnlineMode.announce(this);
    }

    static void tick(Minecraft mc, HostSettings settings) {
        World world = mc.world;
        boolean single = world != null && !world.isMultiplayer && mc.player != null;
        if (running != null && (world == null || running.realms.game.world != world)) {
            running.close("Server closed");
            running.realms.left(world);
            running = null;
        }
        if (running == null && single && (settings.hosting() || settings.commands)) {
            try {
                running = new Host(mc, world, settings);
            } catch (java.io.IOException error) {
                TakenPort.takenMeanwhile(settings, error);
                settings.diagnostics.log(Severity.ERROR, "cannot host (port " + settings.port + "): " + error);
                settings.diagnostics.report(Severity.ERROR, "host.listen", String.valueOf(settings.port), error.toString());
            }
            // the start is not a tick: the host's first tick is the next
            return;
        }
        lazuria.multiplayer.modcode.ModLocalPlayer.nearest = running == null ? null : NearestPlayer::of;
        lazuria.multiplayer.modcode.ModLocalPlayer.block = running == null ? null : NearestPlayer::block;
        lazuria.multiplayer.modcode.ModLocalPlayer.stats = running == null ? null : NearestPlayer::stats;
        lazuria.multiplayer.modcode.ModPlayerY.guests = running == null ? null : GuestPlayer.class;
        lazuria.multiplayer.modcode.PlayerOwnFiles.own = running == null ? null : running.files::own;
        lazuria.multiplayer.modcode.ModMessages.route = running == null ? null : running.messages;
        lazuria.multiplayer.modcode.ModPackets.host = running == null ? null : lazuria.multiplayer.game.wire.GuestPackets::handled;
        if (running != null) running.tick();
    }

    /**
     * Before the world's tick: the world time every 20 ticks, as the official server sends it at the
     * start of its tick (rule {@code time.sync}).
     */
    void sendTimes(long tick) {
        if (lazuria.multiplayer.rules.TimeSync.due(tick)) {
            for (Guest g : playing()) {
                g.sendTime(g.player.world.getTime());
            }
        }
    }

    private void tick() {
        ticks++;
        if (hidden == null) {
            sendTimes(ticks);
        }
        Weather.ticked(this, world); // the game's world ticked before the host's tick
        logins.closeQuits(guests);
        GuestActions.lateBreaks(this); // the official player's dig manager ticks in the world's tick (rule dig.late-break)
        realms.tick(); // the official server ticks every world before its network work (rule dimensions.tick-order)
        lazuria.multiplayer.game.world.DisplayWork.tick(this);
        for (java.net.Socket socket; net != null && (socket = net.accepted()) != null;) {
            try {
                LoginCrowd.enters(guests, new Guest(this, socket));
            } catch (java.io.IOException error) {
                log("connection failed: " + error);
            }
        }
        // the official server ticks its pending logins before the players' connections (rule guests.login-first)
        List<Guest> all = new ArrayList<>(guests);
        all.sort(java.util.Comparator.comparing(g -> g.player != null));
        for (Guest g : all) {
            handle(g);
        }
        guests.removeIf(g -> g.gone);
        PlayerDirectory.tick(this);
        WorldSpawn.tick(this);
        autosave.tick();
        ChunkUnloader.tick(this);
        lazuria.multiplayer.game.world.KeptChunks.tick(this);
        stats.tick();
        for (Realms.Realm r : realms.all()) {
            r.changes.flush();
            r.entities.tick();
        }
        for (Guest g : playing()) {
            g.endTick();
        }
        if (plugins.active()) {
            edits.flush();
            plugins.tick();
        }
        console.process();
        for (Guest g : guests) {
            g.queues.drain(); // the official writer woken in the tick runs once it is over (rule chunks.pacing)
        }
        if (ticks >= stopAt) finishStop();
    }

    /** One guest's network work (the lockstep's agent hooks this method by its name). */
    private void handle(Guest g) {
        g.tickConnection();
    }

    public List<Guest> playing() {
        List<Guest> out = new ArrayList<>();
        for (Guest g : guests) {
            if (g.playing()) {
                out.add(g);
            }
        }
        return out;
    }

    /**
     * Runs a guest's action with the game's player context (the player and its world) pointed at
     * that guest. When the action took the guest to another world, the guest's client follows.
     */
    public void as(GuestPlayer player, Runnable action) {
        PlayerContext.run(this, player, action, false);
    }

    public List<Guest> playingIn(World in) {
        List<Guest> out = new ArrayList<>();
        for (Guest g : playing()) {
            if (g.player.world == in) {
                out.add(g);
            }
        }
        return out;
    }

    /**
     * Whether a guest in that world has the chunk. Asked for each block whose light changes, hundreds of thousands as
     * new land is lit: it makes no list of the guests.
     */
    public boolean watches(World in, long chunk) {
        for (Guest g : guests) {
            if (g.playing() && g.player.world == in && g.view.has(in, chunk)) {
                return true;
            }
        }
        return false;
    }

    /** Before the world saves: guests' files, and the client's own player first in line (its slot in level.dat). */
    /** Returns true when saving is off ({@code save-off}): the save does not happen. */
    boolean saving() {
        if (savingOff) {
            return true;
        }
        logins.savePlayers();
        realms.game.saves.before(realms.game.world, autosave.together());
        if (hidden != null && !world.players.contains(hidden)) {
            players(world).add(0, hidden);
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> players(World world) {
        return (List<Object>) world.players;
    }

    /** A dedicated host stops; a LAN host stops serving and its own game goes on. */
    public void requestStop() {
        if (!settings.dedicated()) {
            close("Server closed");
            return;
        }
        if (stopAt == Long.MAX_VALUE) {
            // the official server's stop kicks no one: once the tick ended it saves the players, then the
            // worlds, and exits (rule dedicated.stop)
            log("Stopping server");
            stopAt = ticks;
        }
    }

    private void finishStop() {
        plugins.close();
        if (accounts != null) accounts.close();
        logins.putDown();
        log("Saving chunks");
        world.save(true, null);
        realms.saveOthers();
        log(conservation.summary());
        log("Stopped");
        System.out.flush();
        lazuria.multiplayer.console.ConsoleTerminal.restore();
        Runtime.getRuntime().halt(restarting ? 75 : 0);
    }

    void close(String reason) {
        plugins.close();
        if (accounts != null) accounts.close();
        for (Guest g : playing()) {
            files.save(g.player);
            g.kick(reason);
        }
        realms.saveOthers();
        if (stopAt == Long.MAX_VALUE) {
            realms.detachAll();
            if (net != null) {
                net.close();
            }
            console.close();
        }
    }

    public void log(String message) {
        log(Severity.INFO, message);
    }

    /** A console line, in server.log at the official server's level ({@code INFO} or {@code WARNING}). */
    public void log(Severity level, String message) {
        if (capture != null) {
            capture.append(capture.length() == 0 ? "" : "\n").append(message);
        }
        settings.diagnostics.log(level, message);
        System.out.println("[host] " + message);
        if (settings.dedicated()) {
            ServerLog.write(settings.gameDir, level, message);
        }
    }

    /** A chat line on the host's own screen (none on a dedicated host). */
    public void localChat(String message) {
        if (hidden == null && mc.gui != null && mc.player != null) {
            HostBridge.passChat = true;
            try {
                mc.gui.addChatMessage(message);
            } finally {
                HostBridge.passChat = false;
            }
        }
    }

    /** {@code save-all}: every guest's file, the game's world (with level.dat), then the host's other worlds. */
    public void saveAll() {
        logins.savePlayers();
        realms.game.world.save(true, null);
        realms.saveOthers();
    }
}
