package lazuria.multiplayer.game.console;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import lazuria.multiplayer.console.CommandRoutes;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Commands players type in chat, routed by owner ({@link CommandRoutes}): the built-in vanilla
 * commands as the official server runs a player's command ({@code /me}, {@code /kill} and
 * {@code /tell} for everyone, the rest through the console handler when the player may), mod
 * commands through the mods' own chat handlers under player-context switching, so "the local player"
 * is whoever typed it. The console runs the built-in commands.
 */
public final class HostCommands {
    static final Set<String> BUILT_IN = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList("help", "?",
            "list", "stop", "save-all", "save-off", "save-on", "op", "deop", "ban-ip", "pardon-ip", "ban", "pardon",
            "kick", "tp", "give", "time", "say", "tell", "whitelist", "me", "kill")));
    private final Host host;
    private final ConsoleCommands console;
    private CommandRoutes routes;
    /** A line handed back to the mods' chat chain: the chat hook lets it through once. */
    private String passing;

    HostCommands(Host host) {
        this.host = host;
        this.console = new ConsoleCommands(host);
    }

    CommandRoutes routes() {
        if (routes == null) {
            Map<String, Set<String>> mods = new java.util.LinkedHashMap<>(ChatCommands.declared(host));
            mods.putAll(host.plugins.commands());
            routes = new CommandRoutes(BUILT_IN, mods, CommandRoutes.pins(host.settings.owners), ChatCommands.chatMods());
            for (String collision : routes.collisions()) {
                host.log("command " + collision);
            }
        }
        return routes;
    }

    /** A console line (no slash). */
    void console(String line) {
        if (line.equalsIgnoreCase("restart") && Boolean.getBoolean("lazuria.host.managed")) {
            console.run(CommandSource.console(host), line);
            return;
        }
        CommandRoutes.Route route = routes().route(line);
        if (plugin(CommandSource.console(host), route)) return;
        if (route.mod() && line.contains(":")) {
            host.log("Mod commands run as a player; type /" + line + " in game.");
            return;
        }
        console.run(CommandSource.console(host), route.builtIn() ? route.line : line);
    }

    /**
     * A player's line that starts with a slash. Returns true when the host answered it; false lets
     * the local player's own chat chain (the mods) have it.
     */
    public boolean player(CommandSource source, String text) {
        String line = text.substring(1);
        if (line.equals(passing)) {
            passing = null;
            return false;
        }
        CommandRoutes.Route route = routes().route(line, source.guest != null);
        if (plugin(source, route)) return true;
        if (route.builtIn() || route.owner.equals("none")) {
            builtIn(source, route.builtIn() ? route.line : line);
            return true;
        }
        if (!source.op()) {
            host.log(source.name() + " tried command: " + line);
            return true;
        }
        host.log(source.name() + " issued mod command: " + line + " (" + route.owner + ")");
        passing = route.line;
        try {
            if (source.guest != null) {
                GuestPlayer p = source.guest.player;
                double[] at = {p.x, p.y, p.z};
                host.as(p, () -> p.sendChat("/" + route.line));
                // a mod's command that moved the guest (a teleport) tells it its place, as the official server's
                // teleport does: its moves count again from the echo (rule commands.mod-move)
                if (source.guest.player == p && (p.x != at[0] || p.y != at[1] || p.z != at[2])) {
                    source.guest.place();
                }
            } else if (!route.line.equals(line)) {
                host.mc.player.sendChat("/" + route.line);
            } else {
                return false;
            }
        } finally {
            passing = null;
        }
        return true;
    }

    /** The official server's {@code runCommand}, plus {@code /help <cmd>}. */
    private boolean plugin(CommandSource source, CommandRoutes.Route route) {
        if (!route.owner.startsWith("plugin:")) return false;
        host.plugins.dispatch(route.owner, route.line, source.name(), source.guest == null && !source.local,
                source.op(), source::send);
        return true;
    }

    private void builtIn(CommandSource source, String line) {
        String lower = line.toLowerCase();
        String[] w = line.split(" ");
        if (lower.startsWith("help ") && w.length > 1) {
            source.send(routes().help(w[1]));
        } else if (lower.startsWith("me ")) {
            String text = "* " + source.name() + " " + line.substring(line.indexOf(" ")).trim();
            host.log(text);
            host.console.broadcast(text, false);
        } else if (lower.startsWith("kill")) {
            PlayerEntity player = source.guest != null ? source.guest.player : source.local ? host.mc.player : null;
            if (player != null) {
                player.takeDamage(null, 1000);
            }
        } else if (lower.startsWith("tell ") && source.guest != null) {
            if (w.length >= 3) {
                String text = line.substring(line.indexOf(" ")).trim();
                text = "§7" + source.name() + " whispers " + text.substring(text.indexOf(" ")).trim();
                host.log(text + " to " + w[1]);
                if (!console.message(w[1], text)) {
                    source.guest.send(new net.minecraft.network.packet.ChatMessagePacket(
                            "§cThere's no player by that name online."));
                }
            }
        } else if (source.op()) {
            host.log(source.name() + " issued server command: " + line);
            // the official server queues an op's command with the console's, run after the tick's trackers
            host.console.later(() -> console.run(source, line));
        } else {
            host.log(source.name() + " tried command: " + line);
        }
    }

    public static String rest(String[] w, int from) {
        StringBuilder out = new StringBuilder();
        for (int i = from; i < w.length; i++) {
            out.append(i == from ? "" : " ").append(w[i]);
        }
        return out.toString();
    }
}
