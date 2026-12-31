package lazuria.tools.bukkit;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.logging.Logger;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.PluginCommandYamlParser;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.SimpleServicesManager;
import org.bukkit.scheduler.BukkitScheduler;

/** The operator supplies the external public Beta API. No CraftServer or NMS game is launched here. */
public final class BukkitBridge implements ServerPlugin {
    private Context context;
    private Server server;
    private BetaManager manager;
    private final SimpleServicesManager services = new SimpleServicesManager();
    private final Map<String, PluginCommand> commands = new LinkedHashMap<>();
    private Views views;
    private BukkitScheduler scheduler;
    private final Logger log = Logger.getLogger("Lazuria.Bukkit");

    public void enable(Context host) throws Exception {
        context = host;
        server = Views.proxy(Server.class, "Lazuria", this::call);
        views = new Views(context, server);
        scheduler = new Tasks(host).scheduler();
        manager = new BetaManager(server, views);
        Bukkit.setServer(server);
        List<Plugin> plugins = load(host.data());
        for (Plugin plugin : plugins) plugin.onLoad();
        for (Plugin plugin : plugins) {
            for (org.bukkit.permissions.Permission permission : plugin.getDescription().getPermissions()) {
                manager.addPermission(permission);
            }
            for (org.bukkit.command.Command cmd : PluginCommandYamlParser.parse(plugin)) {
                if (commands.put(cmd.getName(), (PluginCommand) cmd) != null) {
                    throw new IOException("Conflicting Bukkit command " + cmd.getName());
                }
                register(plugin, cmd.getName());
            }
            manager.enablePlugin(plugin);
            if (!plugin.isEnabled()) throw new IOException("Bukkit could not enable " + plugin);
            host.log(plugin.getDescription().getFullName() + " active");
        }
    }

    private List<Plugin> load(Path folder) throws Exception {
        Map<String, File> files = new LinkedHashMap<>();
        Map<String, List<?>> deps = new LinkedHashMap<>();
        File[] jars = folder.toFile().listFiles(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".jar"));
        if (jars == null) throw new IOException("Cannot read " + folder);
        Arrays.sort(jars);
        for (File file : jars) {
            try (JarFile jar = new JarFile(file)) {
                if (jar.getEntry("plugin.yml") == null) continue;
                PluginDescriptionFile description = new PluginDescriptionFile(jar.getInputStream(jar.getEntry("plugin.yml")));
                String name = description.getName();
                if (!name.matches("[A-Za-z0-9_-]+") || files.put(name, file) != null) {
                    throw new IOException("Duplicate or invalid Bukkit name " + name);
                }
                Object required = description.getDepend();
                deps.put(name, required == null ? java.util.Collections.emptyList() : (List<?>) required);
            }
        }
        List<Plugin> result = new ArrayList<>();
        while (!files.isEmpty()) {
            String next = null;
            for (String name : files.keySet()) {
                if (deps.get(name).stream().allMatch(dep -> manager.getPlugin(dep.toString()) != null)) {
                    next = name;
                    break;
                }
            }
            if (next == null) throw new IOException("Missing or circular Bukkit dependencies: " + deps);
            Plugin plugin = manager.loadPlugin(files.remove(next));
            if (plugin == null) throw new IOException("Bukkit rejected " + next);
            result.add(plugin);
        }
        return result;
    }

    private void register(Plugin plugin, String name) {
        org.bukkit.command.Command raw = commands.get(name);
        if (!(raw instanceof PluginCommand) || ((PluginCommand) raw).getPlugin() != plugin) {
            throw new IllegalStateException("Missing or conflicting Bukkit command " + name);
        }
        PluginCommand command = (PluginCommand) raw;
        bind(name, command);
        for (String alias : command.getAliases()) bind(alias, command);
    }

    private void bind(String label, PluginCommand command) {
        context.command(label.toLowerCase(Locale.ROOT), command.getPermission(), (sender, args) -> {
            CommandSender source = sender.console() ? views.console(sender) : views.player(sender.name());
            if (!command.execute(source, label, args)) sender.reply(command.getUsage());
        });
    }

    private Object call(String method, Object[] args) {
        switch (method) {
            case "getName": return "Lazuria";
            case "getGameVersion": return "b1.7.3";
            case "getVersion": case "getBukkitVersion": case "getPoseidonVersion": return "Lazuria Beta bridge 1";
            case "getLogger": return log;
            case "getPluginManager": return manager.api();
            case "getServicesManager": return services;
            case "getScheduler": return scheduler;
            case "getUpdateFolder": return "";
            case "getCommandAliases": return java.util.Collections.emptyMap();
            case "getOnlinePlayers": return context.online().stream().map(views::player).toArray(Player[]::new);
            case "getPlayer": case "getPlayerExact":
                for (String name : context.online()) {
                    if (name.equalsIgnoreCase(args[0].toString())) return views.player(name);
                }
                return null;
            case "getWorlds": return java.util.Collections.singletonList(views.world(0));
            case "getWorld": return "world".equals(args[0]) ? views.world(0) : null;
            case "getPluginCommand":
                org.bukkit.command.Command command = commands.get((String) args[0]);
                return command instanceof PluginCommand ? command : null;
            case "broadcastMessage":
                List<String> players = context.online();
                for (String name : players) context.tell(name, (String) args[0]);
                return players.size();
            default: throw views.unsupported("Server." + method);
        }
    }

    public void joined(String name) { manager.callEvent(new PlayerJoinEvent(views.player(name), null)); }
    public void left(String name) {
        manager.callEvent(new PlayerQuitEvent(views.player(name), null));
        views.left(name);
    }

    public boolean allow(Change change) {
        if (change.before == change.after || change.cause == Cause.WORLD) return true;
        views.failed = false;
        Player actor = views.actor(change);
        org.bukkit.block.Block before = views.block(change, change.before);
        if (change.before != 0) {
            BlockBreakEvent event = new BlockBreakEvent(before, actor);
            manager.callEvent(event);
            if (event.isCancelled() || views.failed) return false;
        }
        if (change.after != 0) {
            BlockPlaceEvent event = new BlockPlaceEvent(views.block(change, change.after), before.getState(),
                    before, null, actor, true);
            manager.callEvent(event);
            if (!event.canBuild() || event.isCancelled() || views.failed) return false;
        }
        return true;
    }

    public void disable() {
        if (manager != null) manager.disablePlugins();
    }
}
