package lazuria.multiplayer.game.console;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.server.Host;

/** The official console's list commands: ops, bans and the white list, with its messages. */
final class AccessCommands {
    private AccessCommands() {
    }

    /** {@code op}, {@code deop}, {@code ban-ip}, {@code pardon-ip}, {@code ban}, {@code pardon}; false for any other line. */
    static boolean run(Host host, ConsoleCommands console, CommandSource source, String line, String lower) {
        AccessLists lists = host.lists;
        String who = source.name();
        String arg = line.contains(" ") ? line.substring(line.indexOf(" ")).trim() : "";
        if (lower.startsWith("op ")) {
            lists.ops.add(arg.toLowerCase());
            console.success(who, "Opping " + arg);
            console.message(arg, "§eYou are now op!");
        } else if (lower.startsWith("deop ")) {
            lists.ops.remove(arg.toLowerCase());
            console.message(arg, "§eYou are no longer op!");
            console.success(who, "De-opping " + arg);
        } else if (lower.startsWith("ban-ip ")) {
            lists.bannedAddresses.add(arg.toLowerCase());
            console.success(who, "Banning ip " + arg);
        } else if (lower.startsWith("pardon-ip ")) {
            lists.bannedAddresses.remove(arg.toLowerCase());
            console.success(who, "Pardoning ip " + arg);
        } else if (lower.startsWith("ban ")) {
            lists.bannedNames.add(arg.toLowerCase());
            console.success(who, "Banning " + arg);
            for (Guest g : host.playing()) {
                if (g.name.equalsIgnoreCase(arg)) {
                    g.kick("Banned by admin");
                }
            }
        } else if (lower.startsWith("pardon ")) {
            lists.bannedNames.remove(arg.toLowerCase());
            console.success(who, "Pardoning " + arg);
        } else {
            return false;
        }
        lists.save();
        return true;
    }

    static void whitelist(Host host, ConsoleCommands console, CommandSource source, String who, String[] w) {
        if (w.length < 2) {
            return;
        }
        AccessLists lists = host.lists;
        String verb = w[1].toLowerCase();
        if ("on".equals(verb)) {
            console.success(who, "Turned on white-listing");
            lists.whitelist(true);
        } else if ("off".equals(verb)) {
            console.success(who, "Turned off white-listing");
            lists.whitelist(false);
        } else if ("list".equals(verb)) {
            StringBuilder names = new StringBuilder();
            for (String name : lists.whitelist) {
                names.append(name).append(' ');
            }
            source.send("White-listed players: " + names);
        } else if ("add".equals(verb) && w.length == 3) {
            lists.whitelist.add(w[2].toLowerCase());
            lists.save();
            console.success(who, "Added " + w[2].toLowerCase() + " to white-list");
        } else if ("remove".equals(verb) && w.length == 3) {
            lists.whitelist.remove(w[2].toLowerCase());
            lists.save();
            console.success(who, "Removed " + w[2].toLowerCase() + " from white-list");
        } else if ("reload".equals(verb)) {
            lists.reload();
            console.success(who, "Reloaded white-list from file");
        }
    }
}
