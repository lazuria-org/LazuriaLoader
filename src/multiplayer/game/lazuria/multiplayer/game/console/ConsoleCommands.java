package lazuria.multiplayer.game.console;

import lazuria.multiplayer.game.entities.EntityViews;
import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.PlayerDirectory;
import lazuria.multiplayer.game.server.Realms;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.ChatMessagePacket;

/**
 * The official server's console command handler, line for line: the same prefixes, messages and
 * quirks ({@code give} clamps to 1..64 and ignores a wrong argument count; an unknown command is only
 * logged). Players are the guests and, on a LAN host, the host's own player.
 */
final class ConsoleCommands {
    private final Host host;

    ConsoleCommands(Host host) {
        this.host = host;
    }

    void run(CommandSource source, String line) {
        String lower = line.toLowerCase();
        String who = source.name();
        if (lower.startsWith("help") || lower.startsWith("?")) {
            help(source);
        } else if (lower.startsWith("list")) {
            source.send("Connected players: " + PlayerDirectory.listNames(host));
        } else if (lower.equals("restart") && host.settings.dedicated() && Boolean.getBoolean("lazuria.host.managed")) {
            if (source.guest != null || source.local) {
                source.send("Restart from the server console.");
            } else {
                host.restarting = true;
                host.savingOff = false;
                host.console.broadcast("Restarting. Reconnect after startup.");
                host.requestStop();
            }
        } else if (lower.startsWith("stop")) {
            success(who, "Stopping the server..");
            host.requestStop();
        } else if (lower.startsWith("save-all")) {
            success(who, "Forcing save..");
            host.saveAll();
            success(who, "Save complete.");
        } else if (lower.startsWith("save-off")) {
            success(who, "Disabling level saving..");
            host.savingOff = true;
        } else if (lower.startsWith("save-on")) {
            success(who, "Enabling level saving..");
            host.savingOff = false;
        } else if (!AccessCommands.run(host, this, source, line, lower)) {
            players(source, line, lower, who);
        }
    }

    private void players(CommandSource source, String line, String lower, String who) {
        String[] w = line.split(" ");
        if (lower.startsWith("kick ")) {
            String name = line.substring(line.indexOf(" ")).trim();
            Guest target = null;
            for (Guest g : host.playing()) {
                target = g.name.equalsIgnoreCase(name) ? g : target;
            }
            if (target != null) {
                target.kick("Kicked by admin");
                success(who, "Kicking " + target.name);
            } else {
                source.send("Can't find user " + name + ". No kick.");
            }
        } else if (lower.startsWith("tp ")) {
            teleport(source, who, w);
        } else if (lower.startsWith("give ")) {
            give(source, who, w);
        } else if (lower.startsWith("time ")) {
            time(source, who, w);
        } else if (lower.startsWith("say ")) {
            String text = line.substring(line.indexOf(" ")).trim();
            host.log("[" + who + "] " + text);
            host.console.broadcast("§d[Server] " + text, false);
        } else if (lower.startsWith("tell ")) {
            if (w.length >= 3) {
                String text = line.substring(line.indexOf(" ")).trim();
                text = text.substring(text.indexOf(" ")).trim();
                host.log("[" + who + "->" + w[1] + "] " + text);
                text = "§7" + who + " whispers " + text;
                host.log(text);
                if (!message(w[1], text)) {
                    source.send("There's no player by that name online.");
                }
            }
        } else if (lower.startsWith("whitelist ")) {
            AccessCommands.whitelist(host, this, source, who, w);
        } else {
            host.log("Unknown console command. Type \"help\" for help.");
        }
    }

    private void teleport(CommandSource source, String who, String[] w) {
        if (w.length != 3) {
            source.send("Syntax error, please provice a source and a target.");
            return;
        }
        PlayerEntity a = PlayerDirectory.player(host, w[1]);
        PlayerEntity b = PlayerDirectory.player(host, w[2]);
        if (a == null) {
            source.send("Can't find user " + w[1] + ". No tp.");
        } else if (b == null) {
            source.send("Can't find user " + w[2] + ". No tp.");
        } else if (a.dimension != b.dimension) {
            source.send("User " + w[1] + " and " + w[2] + " are in different dimensions. No tp.");
        } else {
            PlayerDirectory.teleport(a, b.x, EntityViews.feet(b), b.z, b.yaw, b.pitch);
            success(who, "Teleporting " + w[1] + " to " + w[2] + ".");
        }
    }

    private void give(CommandSource source, String who, String[] w) {
        if (w.length != 3 && w.length != 4) {
            return;
        }
        PlayerEntity target = PlayerDirectory.player(host, w[1]);
        if (target == null) {
            source.send("Can't find user " + w[1]);
            return;
        }
        try {
            int id = Integer.parseInt(w[2]);
            if (id < 0 || id >= Item.BY_ID.length) {
                // the official server indexes its item table with the id and fails
                host.log("Unexpected exception while parsing console command");
                return;
            }
            if (Item.BY_ID[id] != null && !lazuria.core.KeptOut.contains(id)) {
                success(who, "Giving " + target.name + " some " + id);
                int count = w.length > 3 ? parse(w[3], 1) : 1;
                count = Math.max(1, Math.min(64, count));
                target.dropItem(new ItemStack(id, count, 0));
            } else {
                source.send("There's no item with id " + id);
            }
        } catch (NumberFormatException error) {
            source.send("There's no item with id " + w[2]);
        }
    }

    /**
     * The official server's time command: every world's scheduled ticks move with the clock, so a
     * jump runs none of them early (rule {@code time.command}).
     */
    private void shiftTime(long time) {
        for (Realms.Realm r : host.realms.all()) {
            long shift = time - r.world.getTime();
            for (Object o : (java.util.Collection<?>) lazuria.hooks.b173.Access.world_scheduled_ticks(r.world)) {
                ((net.minecraft.world.ScheduledTick) o).time += shift;
            }
            r.world.setTime(time);
        }
    }

    private void time(CommandSource source, String who, String[] w) {
        if (w.length != 3) {
            return;
        }
        try {
            int value = Integer.parseInt(w[2]);
            if ("add".equalsIgnoreCase(w[1])) {
                shiftTime(host.world.getTime() + value);
                success(who, "Added " + value + " to time");
            } else if ("set".equalsIgnoreCase(w[1])) {
                shiftTime(value);
                success(who, "Set time to " + value);
            } else {
                source.send("Unknown method, use either \"add\" or \"set\"");
            }
        } catch (NumberFormatException error) {
            source.send("Unable to convert time value, " + w[2]);
        }
    }

    private static int parse(String text, int fallback) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException error) {
            return fallback;
        }
    }

    /** {@code sendSuccess}: a grey line to every op, and the log. */
    void success(String who, String message) {
        String text = who + ": " + message;
        PlayerDirectory.toOps(host, "§7(" + text + ")");
        host.log(text);
    }

    /** A chat line to one player by name; false when no such player is online. */
    boolean message(String name, String text) {
        for (Guest g : host.playing()) {
            if (g.name.equalsIgnoreCase(name)) {
                g.send(new ChatMessagePacket(text));
                return true;
            }
        }
        if (host.hidden == null && host.mc.player != null && host.mc.player.name.equalsIgnoreCase(name)) {
            host.localChat(text);
            return true;
        }
        return false;
    }

    private static void help(CommandSource source) {
        String[] lines = {"To run the server without a gui, start it like this:",
            "   java -Xmx1024M -Xms1024M -jar minecraft_server.jar nogui", "Console commands:",
            "   help  or  ?               shows this message",
            "   kick <player>             removes a player from the server",
            "   ban <player>              bans a player from the server",
            "   pardon <player>           pardons a banned player so that they can connect again",
            "   ban-ip <ip>               bans an IP address from the server",
            "   pardon-ip <ip>            pardons a banned IP address so that they can connect again",
            "   op <player>               turns a player into an op",
            "   deop <player>             removes op status from a player",
            "   tp <player1> <player2>    moves one player to the same location as another player",
            "   give <player> <id> [num]  gives a player a resource",
            "   tell <player> <message>   sends a private message to a player",
            "   stop                      gracefully stops the server",
            "   save-all                  forces a server-wide level save",
            "   save-off                  disables terrain saving (useful for backup scripts)",
            "   save-on                   re-enables terrain saving",
            "   list                      lists all currently connected players",
            "   say <message>             broadcasts a message to all players",
            "   time <add|set> <amount>   adds to or sets the world time (0-24000)"};
        for (String line : lines) {
            source.send(line);
        }
    }
}
