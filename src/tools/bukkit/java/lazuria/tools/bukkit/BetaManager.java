package lazuria.tools.bukkit;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Server;
import org.bukkit.event.Event;
import org.bukkit.event.Listener;
import org.bukkit.permissions.Permission;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPluginLoader;

/** Public listener API of Beta. Avoid the reference implementation's dependencies on its own game server. */
final class BetaManager {
    private final JavaPluginLoader loader;
    private final Map<String, Plugin> plugins = new LinkedHashMap<>();
    private final Map<String, Permission> permissions = new LinkedHashMap<>();
    private final Map<Event.Type, List<RegisteredListener>> events = new EnumMap<>(Event.Type.class);
    private final PluginManager api;
    private final Views views;
    private boolean failed;

    BetaManager(Server server, Views views) {
        this.views = views;
        loader = new JavaPluginLoader(server);
        api = Views.proxy(PluginManager.class, "Beta plugin manager", this::call);
    }

    PluginManager api() { return api; }
    Plugin getPlugin(String name) { return plugins.get(name); }
    Plugin loadPlugin(File file) throws Exception {
        Plugin plugin = loader.loadPlugin(file);
        plugins.put(plugin.getDescription().getName(), plugin);
        return plugin;
    }

    void enablePlugin(Plugin plugin) {
        loader.enablePlugin(plugin);
        if (failed || views.failed) throw new IllegalStateException("Unsupported API during enable of " + plugin);
    }

    void disablePlugins() {
        List<Plugin> reverse = new ArrayList<>(plugins.values());
        Collections.reverse(reverse);
        for (Plugin plugin : reverse) {
            if (plugin.isEnabled()) loader.disablePlugin(plugin);
        }
        plugins.clear();
        events.clear();
    }

    void addPermission(Permission permission) { permissions.put(permission.getName(), permission); }

    void callEvent(Event event) {
        List<RegisteredListener> listeners = events.get(event.getType());
        if (listeners == null) return;
        for (RegisteredListener listener : new ArrayList<>(listeners)) {
            if (listener.getPlugin().isEnabled()) listener.callEvent(event);
        }
    }

    private Object call(String method, Object[] args) {
        switch (method) {
            case "getPlugin": return getPlugin((String) args[0]);
            case "getPlugins": return plugins.values().toArray(new Plugin[0]);
            case "isPluginEnabled":
                Plugin p = args[0] instanceof Plugin ? (Plugin) args[0] : getPlugin((String) args[0]);
                return p != null && p.isEnabled();
            case "callEvent": callEvent((Event) args[0]); return null;
            case "registerEvent":
                Event.Type type = (Event.Type) args[0];
                if (type != Event.Type.PLAYER_JOIN && type != Event.Type.PLAYER_QUIT && type != Event.Type.BLOCK_BREAK
                        && type != Event.Type.BLOCK_PLACE && type != Event.Type.PLUGIN_ENABLE && type != Event.Type.PLUGIN_DISABLE) {
                    failed = true;
                    throw views.unsupported("event " + type);
                }
                Listener receiver = (Listener) args[1];
                EventExecutor executor = args.length == 5 ? (EventExecutor) args[2] : loader.createExecutor(type, receiver);
                Event.Priority priority = (Event.Priority) args[args.length - 2];
                Plugin owner = (Plugin) args[args.length - 1];
                List<RegisteredListener> listeners = events.computeIfAbsent(type, k -> new ArrayList<>());
                listeners.add(new RegisteredListener(receiver, executor, priority, owner));
                listeners.sort(java.util.Comparator.comparing(RegisteredListener::getPriority));
                return null;
            case "getPermission": return permissions.get(args[0]);
            case "addPermission": addPermission((Permission) args[0]); return null;
            case "getPermissions": return new java.util.LinkedHashSet<>(permissions.values());
            case "getPermissionSubscriptions": case "getDefaultPermSubscriptions": return Collections.emptySet();
            case "recalculatePermissionDefaults": return null;
            default: throw views.unsupported("PluginManager." + method);
        }
    }
}
