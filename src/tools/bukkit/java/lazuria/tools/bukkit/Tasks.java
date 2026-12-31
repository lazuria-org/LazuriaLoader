package lazuria.tools.bukkit;

import java.util.HashMap;
import java.util.Map;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;

final class Tasks {
    private final ServerPlugin.Context context;
    private final Map<Integer, Plugin> owners = new HashMap<>();
    private int next;

    Tasks(ServerPlugin.Context context) { this.context = context; }

    BukkitScheduler scheduler() {
        return Views.proxy(BukkitScheduler.class, "tick scheduler", (method, args) -> {
            switch (method) {
                case "cancelTasks": owners.values().removeIf(plugin -> plugin == args[0]); return null;
                case "cancelTask": owners.remove(args[0]); return null;
                case "cancelAllTasks": owners.clear(); return null;
                case "isQueued": return owners.containsKey(args[0]);
                case "scheduleSyncDelayedTask": case "scheduleSyncRepeatingTask":
                    int id = ++next;
                    int delay = args.length > 2 ? Math.max(1, Math.toIntExact((Long) args[2])) : 1;
                    int period = args.length > 3 ? Math.max(1, Math.toIntExact((Long) args[3])) : 0;
                    owners.put(id, (Plugin) args[0]);
                    enqueue(id, (Runnable) args[1], delay, period);
                    return id;
                default: throw new UnsupportedOperationException("Unsupported Bukkit scheduler call " + method);
            }
        });
    }

    private void enqueue(int id, Runnable body, int delay, int period) {
        context.schedule(delay, () -> {
            Plugin plugin = owners.get(id);
            if (plugin == null || !plugin.isEnabled()) return;
            if (period == 0) owners.remove(id);
            else enqueue(id, body, period, period);
            body.run();
        });
    }
}
