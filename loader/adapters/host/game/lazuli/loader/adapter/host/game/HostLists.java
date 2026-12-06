package lazuli.loader.adapter.host.game;

/** The list commands: ops, bans and the white list. */
final class HostLists {
    private HostLists() {
    }

    static boolean run(Host host, HostConsole console, Guest from, String name, String[] w) {
        AccessLists lists = host.lists;
        String arg = w.length > 1 ? w[1].toLowerCase() : "";
        switch (name) {
            case "op":
                lists.ops.add(arg);
                break;
            case "deop":
                lists.ops.remove(arg);
                break;
            case "ban":
                lists.bannedNames.add(arg);
                kick(host, arg, "Banned by admin");
                break;
            case "pardon":
                lists.bannedNames.remove(arg);
                break;
            case "ban-ip":
                lists.bannedAddresses.add(arg);
                break;
            case "pardon-ip":
                lists.bannedAddresses.remove(arg);
                break;
            case "whitelist":
                whitelist(lists, console, from, arg, w.length > 2 ? w[2].toLowerCase() : "");
                break;
            default:
                return false;
        }
        lists.save();
        host.log((from == null ? "CONSOLE" : from.name) + ": " + String.join(" ", w));
        return true;
    }

    private static void whitelist(AccessLists lists, HostConsole console, Guest from, String verb, String who) {
        switch (verb) {
            case "on":
                lists.whitelistOn = true;
                break;
            case "off":
                lists.whitelistOn = false;
                break;
            case "add":
                lists.whitelist.add(who);
                break;
            case "remove":
                lists.whitelist.remove(who);
                break;
            case "list":
                console.reply(from, "White-listed players: " + String.join(", ", lists.whitelist));
                break;
            default:
                console.reply(from, "Usage: whitelist <on|off|list|add|remove> [player]");
        }
    }

    private static void kick(Host host, String name, String reason) {
        for (Guest g : host.playing()) {
            if (g.name.equalsIgnoreCase(name)) {
                g.kick(reason);
            }
        }
    }
}
