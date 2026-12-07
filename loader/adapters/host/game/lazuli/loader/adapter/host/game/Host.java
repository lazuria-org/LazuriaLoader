package lazuli.loader.adapter.host.game;

import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import lazuli.loader.spi.Severity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.mob.player.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.network.packet.PingHostPacket;
import net.minecraft.network.packet.PlayerHealthPacket;
import net.minecraft.network.packet.WorldTimePacket;
import net.minecraft.world.World;

/**
 * A single-player world served to guests. It starts when a single-player world is open and hosting
 * is on, and stops when that world closes. Each tick, after the game's own tick: new connections,
 * every guest's packets (each guest's errors kick that guest only), block, block entity and entity
 * changes, chunks, time and health.
 */
final class Host {
    static Host running;
    final Minecraft mc;
    final World world;
    final HostSettings settings;
    final List<Guest> guests = new ArrayList<>();
    final WorldChanges changes = new WorldChanges(this);
    final EntityViews entities = new EntityViews(this);
    final Logins logins = new Logins(this);
    final Conservation conservation = new Conservation(this);
    final PlayerFiles files;
    final AccessLists lists;
    final HostConsole console;
    final String registry = Registry.snapshot();
    final HostNet net;
    /** Dedicated: the client's own player, which stands for no one and stays out of the world's players. */
    final Entity hidden;
    /** The guest whose action runs now; the game's player context points at it. */
    GuestPlayer context;
    long ticks;
    private long stopAt = Long.MAX_VALUE;

    private Host(Minecraft mc, World world, HostSettings settings) throws java.io.IOException {
        this.mc = mc;
        this.world = world;
        this.settings = settings;
        this.hidden = settings.dedicated() ? mc.player : null;
        this.files = new PlayerFiles(world, settings);
        this.lists = new AccessLists(settings.gameDir);
        this.console = new HostConsole(this);
        world.addEventListener(changes);
        for (Object e : world.entities) {
            entities.add((Entity) e);
        }
        this.net = new HostNet(this);
    }

    static void tick(Minecraft mc, HostSettings settings) {
        World world = mc.world;
        boolean single = world != null && !world.isMultiplayer && mc.player != null;
        if (running != null && running.world != world) {
            running.close("Server closed");
            running = null;
        }
        if (running == null && single && settings.hosting()) {
            try {
                running = new Host(mc, world, settings);
            } catch (java.io.IOException error) {
                settings.diagnostics.log(Severity.ERROR, "cannot host on port " + settings.port + ": " + error);
                settings.diagnostics.report(Severity.ERROR, "host.listen", String.valueOf(settings.port), error.toString());
                return;
            }
        }
        if (running != null) {
            running.tick();
        }
    }

    private void tick() {
        ticks++;
        if (hidden != null) {
            world.players.remove(hidden);
        }
        for (Socket socket; (socket = net.accepted()) != null;) {
            try {
                guests.add(new Guest(this, socket));
            } catch (java.io.IOException error) {
                log("connection failed: " + error);
            }
        }
        for (Guest g : new ArrayList<>(guests)) {
            handle(g);
        }
        guests.removeIf(g -> g.gone);
        changes.flush();
        entities.tick();
        for (Guest g : playing()) {
            g.view.tick(settings.chunksPerTick);
            g.placeIfFilled();
            if (g.player.health != g.lastHealth) {
                g.lastHealth = g.player.health;
                PlayerHealthPacket health = new PlayerHealthPacket();
                health.health = g.player.health;
                g.send(health);
            }
            if (ticks % 20 == 0) {
                g.send(new PingHostPacket());
                WorldTimePacket time = new WorldTimePacket();
                time.time = world.getTime();
                g.send(time);
            }
        }
        console.process();
        if (ticks >= stopAt) {
            finishStop();
        }
    }

    private void handle(Guest g) {
        try {
            g.connection.tick();
            if (g.player == null && !g.closed && ++g.loginTicks >= 600) {
                g.kick("Took too long to log in");
            }
            if (g.closed && !g.gone && ticks >= g.closeAt) {
                g.connection.close("disconnect.closed", new Object[0]);
                g.connection.tick();
            }
        } catch (RuntimeException error) {
            settings.diagnostics.log(Severity.ERROR, "guest " + g.name + ": " + stack(error));
            g.kick("Internal server error");
        }
    }

    List<Guest> playing() {
        List<Guest> out = new ArrayList<>();
        for (Guest g : guests) {
            if (g.playing()) {
                out.add(g);
            }
        }
        return out;
    }

    /** Runs a guest's action with the game's player context pointed at that guest. */
    void as(GuestPlayer player, Runnable action) {
        ClientPlayerEntity previous = mc.player;
        GuestPlayer previousContext = context;
        mc.player = player;
        context = player;
        try {
            action.run();
        } finally {
            mc.player = previous;
            context = previousContext;
        }
    }

    /** Before the world saves: guests' files, and the client's own player first in line (its slot in level.dat). */
    void saving() {
        for (Guest g : playing()) {
            files.save(g.player);
        }
        if (hidden != null && !world.players.contains(hidden)) {
            players(world).add(0, hidden);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> players(World world) {
        return (List<Object>) world.players;
    }

    void requestStop() {
        if (stopAt == Long.MAX_VALUE) {
            log("Stopping server");
            close("Server closed");
            stopAt = ticks + 10;
        }
    }

    private void finishStop() {
        log("Saving chunks");
        world.save(true, null);
        log(conservation.summary());
        log("Stopped");
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }

    void close(String reason) {
        for (Guest g : playing()) {
            files.save(g.player);
            g.kick(reason);
        }
        if (stopAt == Long.MAX_VALUE) {
            world.removeEventListener(changes);
            net.close();
        }
    }

    void log(String message) {
        settings.diagnostics.log(Severity.INFO, message);
        System.out.println("[host] " + message);
    }

    static String stack(Throwable error) {
        java.io.StringWriter out = new java.io.StringWriter();
        error.printStackTrace(new java.io.PrintWriter(out));
        return out.toString();
    }
}
