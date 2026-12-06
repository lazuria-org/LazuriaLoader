package lazuli.loader.adapter.host.game;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** The original server's console commands, for the console and for ops in chat. */
final class HostCommands {
    private final Host host;
    private final HostConsole console;

    HostCommands(Host host, HostConsole console) {
        this.host = host;
        this.console = console;
    }

    void run(Guest from, String line) {
        String[] w = line.split(" +");
        String name = w[0].toLowerCase();
        if (from != null && !host.lists.op(from.name) && !name.equals("tell") && !name.equals("me")
                && !name.equals("list")) {
            console.reply(from, "§cYou are not allowed to do that.");
            return;
        }
        String who = from == null ? "CONSOLE" : from.name;
        switch (name) {
            case "list":
                StringBuilder names = new StringBuilder();
                for (Guest g : host.playing()) {
                    names.append(names.length() == 0 ? "" : ", ").append(g.name);
                }
                console.reply(from, "Connected players: " + names);
                return;
            case "stop":
                host.requestStop();
                return;
            case "save-all":
                host.log(who + ": Forcing save..");
                host.world.save(true, null);
                host.log(who + ": Save complete.");
                return;
            case "say":
                console.broadcast("§d[Server] " + rest(w, 1));
                return;
            case "tell":
            case "me":
                talk(from, who, name, w);
                return;
            case "time":
                time(from, w);
                return;
            case "give":
                give(from, w);
                return;
            case "tp":
                teleport(from, w);
                return;
            case "kick":
                Guest target = w.length > 1 ? find(w[1]) : null;
                if (target != null) {
                    target.kick(w.length > 2 ? rest(w, 2) : "Kicked by admin");
                }
                return;
            default:
                if (!HostLists.run(host, console, from, name, w)) {
                    console.reply(from, "Unknown console command. Type \"help\" for help.");
                }
        }
    }

    private void talk(Guest from, String who, String name, String[] w) {
        if (name.equals("me")) {
            console.broadcast("* " + who + " " + rest(w, 1));
            return;
        }
        Guest target = w.length > 2 ? find(w[1]) : null;
        if (target == null) {
            console.reply(from, "There's no player by that name online.");
            return;
        }
        console.reply(target, who + " whispers " + rest(w, 2));
    }

    private void time(Guest from, String[] w) {
        if (w.length != 3) {
            console.reply(from, "Usage: time <set|add> <amount>");
            return;
        }
        long value = Long.parseLong(w[2]);
        host.world.setTime(w[1].equals("add") ? host.world.getTime() + value : value);
        console.reply(from, (w[1].equals("add") ? "Added " : "Set time to ") + value);
    }

    private void give(Guest from, String[] w) {
        Guest target = w.length >= 3 ? find(w[1]) : null;
        if (target == null) {
            console.reply(from, "Usage: give <player> <id> [count]");
            return;
        }
        int id = Integer.parseInt(w[2]);
        int count = w.length > 3 ? Integer.parseInt(w[3]) : 1;
        if (id < 0 || id >= Item.BY_ID.length || Item.BY_ID[id] == null) {
            console.reply(from, "There's no item with id " + id);
            return;
        }
        host.log("Giving " + target.name + " some " + id);
        target.player.dropItem(new ItemStack(id, count, 0));
    }

    private void teleport(Guest from, String[] w) {
        Guest a = w.length == 3 ? find(w[1]) : null;
        Guest b = w.length == 3 ? find(w[2]) : null;
        if (a == null || b == null) {
            console.reply(from, "Usage: tp <player> <player>");
            return;
        }
        a.player.setPositionAndAngles(b.player.x, EntityViews.feet(b.player), b.player.z, b.player.yaw, b.player.pitch);
        a.send(Logins.position(a.player));
    }

    Guest find(String name) {
        for (Guest g : host.playing()) {
            if (g.name.equalsIgnoreCase(name)) {
                return g;
            }
        }
        return null;
    }

    static String rest(String[] w, int from) {
        StringBuilder out = new StringBuilder();
        for (int i = from; i < w.length; i++) {
            out.append(i == from ? "" : " ").append(w[i]);
        }
        return out.toString();
    }
}
