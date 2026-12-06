package lazuli.loader.adapter.host.game;

import java.nio.file.Path;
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
    final int chunksPerTick;
    final int packet;
    final Diagnostics diagnostics;

    HostSettings(Environment env, Diagnostics diagnostics) {
        mode = env.property("host.mode", "off");
        join = env.property("host.join", "off").equals("on");
        bind = env.property("host.bind", "0.0.0.0");
        port = Integer.parseInt(env.property("host.port", "25565"));
        viewDistance = Math.max(3, Math.min(15, Integer.parseInt(env.property("host.view-distance", "10"))));
        maxPlayers = Integer.parseInt(env.property("host.max-players", "20"));
        broadcast = env.property("host.broadcast", "on").equals("on");
        discover = env.property("host.discover", "off").equals("on");
        motd = env.property("host.motd", "A lazuli-loader world");
        world = env.property("host.world", "world");
        seed = Long.parseLong(env.property("host.seed", "0"));
        gameDir = env.gameDir();
        trace = env.property("host.trace", "");
        traceEvery = Integer.parseInt(env.property("host.trace-every", "20"));
        traceBox = env.property("host.trace-box", "");
        script = env.property("host.script", "");
        chunksPerTick = Integer.parseInt(env.property("host.chunks-per-tick", "6"));
        packet = Integer.parseInt(env.property("host.packet", "209"));
        this.diagnostics = diagnostics;
    }

    boolean hosting() {
        return !mode.equals("off");
    }

    boolean dedicated() {
        return mode.equals("dedicated");
    }
}
