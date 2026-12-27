package lazuria.multiplayer.console;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which owner answers a command. Owners are {@code minecraft} (the host's built-in vanilla
 * commands), {@code plugin:<id>} and {@code mod:<id>}. An unqualified name goes to the owner a
 * {@code [command_owners]} pin names, else a mod, else a plugin, else the built-in, so a pack keeps
 * the behaviour its mods expect. A guest's name goes to a plugin, else the built-in, else a mod: a
 * client on a server expects the official server's commands (a cheat menu sends its {@code give})
 * (rule {@code commands.guest-original}). {@code /<owner>:<name>} always reaches that owner. A name no owner
 * declares goes to the mods' chat chain when any mod reads chat (it may know commands a scan missed).
 */
public final class CommandRoutes {
    /** Where one command line goes. */
    public static final class Route {
        /** {@code minecraft}, {@code mod:<id>}, {@code plugin:<id>}, {@code mod:*} (the mods' chat chain) or {@code none}. */
        public final String owner;
        /** The command name, lower case, without the owner prefix. */
        public final String name;
        /** The line without the slash and without the owner prefix. */
        public final String line;

        Route(String owner, String name, String line) {
            this.owner = owner;
            this.name = name;
            this.line = line;
        }

        public boolean builtIn() {
            return owner.equals("minecraft");
        }

        public boolean mod() {
            return owner.startsWith("mod:");
        }
    }

    private final Map<String, Set<String>> owners = new TreeMap<>();
    private final Map<String, String> pins;
    private final boolean chatMods;

    /**
     * @param builtIn the host's vanilla command names
     * @param declared owner ({@code mod:<id>} or {@code plugin:<id>}) to the names it answers
     * @param pins command name to the owner the config pins
     * @param chatMods whether any mod reads the local player's chat
     */
    public CommandRoutes(Set<String> builtIn, Map<String, Set<String>> declared, Map<String, String> pins,
            boolean chatMods) {
        for (String name : builtIn) {
            owners.computeIfAbsent(name, k -> new TreeSet<>()).add("minecraft");
        }
        for (Map.Entry<String, Set<String>> e : declared.entrySet()) {
            for (String name : e.getValue()) {
                owners.computeIfAbsent(name.toLowerCase(), k -> new TreeSet<>()).add(e.getKey());
            }
        }
        this.pins = pins;
        this.chatMods = chatMods || declared.keySet().stream().anyMatch(o -> o.startsWith("mod:"));
    }

    /** {@code "tp=mod:x;give=minecraft"}, the form the loader settings carry {@code [command_owners]} in. */
    public static Map<String, String> pins(String text) {
        Map<String, String> out = new TreeMap<>();
        for (String pair : text.split(";")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                out.put(pair.substring(0, eq).trim().toLowerCase(), pair.substring(eq + 1).trim());
            }
        }
        return out;
    }

    /** Routes a command line given without its slash, as the host's own player or the console types it. */
    public Route route(String line) {
        return route(line, false);
    }

    /** Routes a command line given without its slash; a guest's unqualified name prefers the built-in. */
    public Route route(String line, boolean guest) {
        String head = line.split(" ", 2)[0];
        String rest = line.substring(head.length());
        int colon = head.indexOf(':');
        if (colon > 0) {
            String prefix = head.substring(0, colon).toLowerCase();
            String name = head.substring(colon + 1).toLowerCase();
            String owner = prefix.equals("minecraft") ? "minecraft" : ownerById(prefix, name);
            return new Route(owner, name, name + rest);
        }
        String name = head.toLowerCase();
        return new Route(winner(name, guest), name, line);
    }

    private String ownerById(String id, String name) {
        for (String owner : owners.getOrDefault(name, Collections.<String>emptySet())) {
            if (owner.substring(owner.indexOf(':') + 1).equalsIgnoreCase(id)) {
                return owner;
            }
        }
        return "none";
    }

    /** The owner an unqualified name goes to, for the host's own player and the console. */
    public String winner(String name) {
        return winner(name, false);
    }

    /** The owner an unqualified name goes to; a guest gets the built-in before any mod. */
    public String winner(String name, boolean guest) {
        Set<String> all = owners.getOrDefault(name, Collections.<String>emptySet());
        String pin = pins.get(name);
        if (pin != null && (all.contains(pin) || pin.startsWith("mod:") && chatMods)) {
            return pin;
        }
        if (guest) {
            for (String owner : all) {
                if (owner.startsWith("plugin:")) {
                    return owner;
                }
            }
            if (all.contains("minecraft")) {
                return "minecraft";
            }
        }
        for (String kind : new String[] {"mod:", "plugin:"}) {
            for (String owner : all) {
                if (owner.startsWith(kind)) {
                    return owner;
                }
            }
        }
        if (all.contains("minecraft")) {
            return "minecraft";
        }
        return chatMods ? "mod:*" : "none";
    }

    /** Every name with more than one owner: {@code tp: minecraft, mod:spc -> mod:spc}. */
    public List<String> collisions() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Set<String>> e : owners.entrySet()) {
            if (e.getValue().size() > 1) {
                out.add(e.getKey() + ": " + String.join(", ", e.getValue()) + " -> " + winner(e.getKey())
                        + (pins.containsKey(e.getKey()) ? " (pinned)" : ""));
            }
        }
        return out;
    }

    /** {@code /help <cmd>}: who answers it, and how to reach the others. */
    public String help(String name) {
        String lower = name.toLowerCase();
        Set<String> all = owners.getOrDefault(lower, Collections.<String>emptySet());
        String winner = winner(lower);
        if (all.isEmpty()) {
            return winner.equals("mod:*") ? "/" + lower + " is not declared; the mods' chat handlers get it"
                    : "Unknown command /" + lower;
        }
        StringBuilder out = new StringBuilder("/" + lower + " is answered by " + winner);
        for (String owner : all) {
            if (!owner.equals(winner)) {
                out.append("; /").append(owner.equals("minecraft") ? "minecraft" : owner.substring(owner.indexOf(':') + 1))
                        .append(':').append(lower).append(" reaches ").append(owner);
            }
        }
        return out.toString();
    }
}
