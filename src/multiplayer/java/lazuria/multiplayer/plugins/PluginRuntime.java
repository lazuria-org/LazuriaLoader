package lazuria.multiplayer.plugins;

import java.io.IOException;
import java.io.Reader;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import lazuria.multiplayer.plugins.api.ServerPlugin.Access;
import lazuria.multiplayer.plugins.api.ServerPlugin.Change;
import lazuria.multiplayer.plugins.api.ServerPlugin.Command;
import lazuria.multiplayer.plugins.api.ServerPlugin.Sender;

/** One dedicated server. A failed protection plugin never silently turns a protected world into a public one. */
public final class PluginRuntime {
    private final Thread owner = Thread.currentThread();
    private final Access game;
    private final Map<String, Slot> active = new LinkedHashMap<>();
    private final Properties permissions = new Properties();
    private final PriorityQueue<Task> tasks = new PriorityQueue<>();
    private boolean voting, closed, observing, resolving;
    private ServerPlugin.PermissionSource provider;
    public boolean observing() { return observing; }
    private long tick, serial;

    public static boolean installed(Path dir) {
        Path folder = dir.resolve("plugins");
        if (!Files.isDirectory(folder)) return false;
        try (java.util.stream.Stream<Path> files = Files.list(folder)) {
            return files.anyMatch(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"));
        } catch (IOException error) {
            throw new IllegalStateException("Cannot inspect " + folder, error);
        }
    }

    public PluginRuntime(Access game) {
        this.game = game;
    }

    public void start(Path root, boolean guards) {
        try {
            Path grants = root.resolve("permissions.properties");
            if (Files.isRegularFile(grants)) {
                try (Reader reader = Files.newBufferedReader(grants, StandardCharsets.UTF_8)) {
                    permissions.load(reader);
                }
            }
            new PluginFiles(this, root).load(guards);
        } catch (Exception | LinkageError e) {
            close();
            throw new IllegalStateException("Cannot start dedicated plugins in " + root + ": " + e, e);
        }
    }

    public void add(String id, Path data, ServerPlugin plugin, URLClassLoader loader) throws Exception {
        check();
        if (!id.matches("[a-z0-9_-]{1,64}") || active.containsKey(id)) {
            throw new IllegalArgumentException("invalid or duplicate plugin id: " + id);
        }
        Slot slot = new Slot(id, data, plugin, loader);
        active.put(id, slot);
        if (plugin instanceof ServerPlugin.PermissionSource) {
            if (provider != null) throw new IllegalStateException("Multiple permission providers");
            provider = (ServerPlugin.PermissionSource) plugin;
        }
        plugin.enable(slot);
        slot.ready = true;
        observing |= plugin.observeChanges();
        slot.log("enabled");
    }

    public boolean active() { return !active.isEmpty(); }

    public boolean reservesName(String player) {
        check();
        for (Slot slot : active.values()) {
            try {
                if (slot.plugin.reservesName(player)) return true;
            } catch (RuntimeException | LinkageError failure) {
                return true;
            }
        }
        return false;
    }

    public Map<String, Set<String>> commands() {
        Map<String, Set<String>> names = new LinkedHashMap<>();
        for (Slot slot : active.values()) {
            names.put("plugin:" + slot.id, new LinkedHashSet<>(slot.commands.keySet()));
        }
        return names;
    }

    public void dispatch(String route, String line, String name, boolean console, boolean op, Consumer<String> reply) {
        check();
        Slot slot = active.get(route.substring("plugin:".length()));
        String[] words = line.trim().split("\\s+");
        String key = words[0].toLowerCase(Locale.ROOT);
        Sender sender = new Sender() {
            public String name() { return name; }
            public boolean op() { return op; }
            public boolean console() { return console; }
            public boolean has(String node) { return console || permitted(name, node, op); }
            public void reply(String text) { check(); reply.accept(text); }
        };
        if (!sender.has(slot.nodes.get(key))) {
            sender.reply("Permission denied.");
            return;
        }
        try {
            slot.commands.get(key).run(sender, java.util.Arrays.copyOfRange(words, 1, words.length));
        } catch (Exception | LinkageError error) {
            slot.log("command " + key + " failed: " + error);
            sender.reply("Command failed. See server.log.");
        }
    }

    private boolean permitted(String name, String node, boolean op) {
        if (node == null || node.isEmpty()) return true;
        check();
        String direct = permissions.getProperty(name.toLowerCase(Locale.ROOT) + "." + node);
        if (direct != null) return Boolean.parseBoolean(direct);
        if (provider != null) {
            if (resolving) return false;
            resolving = true;
            try {
                Boolean decision = provider.permission(name, node);
                if (decision != null) return decision;
            } catch (RuntimeException | LinkageError error) {
                game.log("Permission provider failed, denying " + node + ": " + error);
                return false;
            } finally {
                resolving = false;
            }
        }
        String fallback = permissions.getProperty("*." + node);
        return fallback == null ? op : Boolean.parseBoolean(fallback);
    }

    public boolean allow(Change change) {
        check();
        if (voting) return false;
        voting = true;
        try {
            for (Slot slot : active.values()) {
                try {
                    if (!slot.plugin.allow(change)) return false;
                } catch (RuntimeException | LinkageError error) {
                    slot.log("refusing edit after listener failure: " + error);
                    return false;
                }
            }
            return true;
        } finally {
            voting = false;
        }
    }

    public void changed(Change change) { notifyAllPlugins(plugin -> { if (plugin.observeChanges()) plugin.changed(change); }); }
    public void joined(String player) { notifyAllPlugins(plugin -> plugin.joined(player)); }
    public void left(String player) { notifyAllPlugins(plugin -> plugin.left(player)); }

    private void notifyAllPlugins(Consumer<ServerPlugin> event) {
        check();
        for (Slot slot : active.values()) {
            try {
                event.accept(slot.plugin);
            } catch (RuntimeException | LinkageError error) {
                slot.log("listener failed: " + error);
            }
        }
    }

    public void tick() {
        check();
        tick++;
        while (!tasks.isEmpty() && tasks.peek().due <= tick) {
            Task task = tasks.remove();
            try {
                task.body.run();
            } catch (RuntimeException | LinkageError error) {
                task.slot.log("task failed: " + error);
            }
        }
    }

    public void close() {
        if (closed) return;
        check();
        List<Slot> slots = new ArrayList<>(active.values());
        Collections.reverse(slots);
        for (Slot slot : slots) {
            try {
                slot.plugin.disable();
            } catch (Exception | LinkageError error) {
                slot.log("disable failed: " + error);
            } finally {
                if (slot.loader != null) {
                    try { slot.loader.close(); } catch (IOException error) { slot.log(error.toString()); }
                }
            }
        }
        tasks.clear();
        active.clear();
        provider = null;
        closed = true;
    }

    private void check() {
        if (closed || Thread.currentThread() != owner) throw new IllegalStateException("inactive or off game thread");
    }

    private final class Slot implements ServerPlugin.Context {
        final String id;
        final Path data;
        final ServerPlugin plugin;
        final URLClassLoader loader;
        final Map<String, Command> commands = new LinkedHashMap<>();
        final Map<String, String> nodes = new LinkedHashMap<>();
        boolean ready;

        Slot(String id, Path data, ServerPlugin plugin, URLClassLoader loader) {
            this.id = id;
            this.data = data;
            this.plugin = plugin;
            this.loader = loader;
        }

        public Path data() { return data; }
        public void log(String text) { check(); game.log("[plugin " + id + "] " + text); }
        public void command(String name, String permission, Command command) {
            check();
            if (ready || !name.matches("[a-z0-9_?-]+") || commands.containsKey(name) || command == null) {
                throw new IllegalArgumentException("invalid, late or duplicate command: " + name);
            }
            commands.put(name, command);
            nodes.put(name, permission);
        }
        public void schedule(int delay, Runnable body) {
            check();
            if (delay < 1 || body == null) throw new IllegalArgumentException("schedule at least one tick ahead");
            tasks.add(new Task(this, tick + delay, serial++, body));
        }
        public List<String> online() { check(); return game.online(); }
        public List<String> mods() { check(); return game.mods(); }
        public boolean op(String player) { check(); return game.op(player); }
        public boolean has(String player, String node) { return permitted(player, node, op(player)); }
        public void tell(String player, String text) { check(); game.tell(player, text); }
        public ServerPlugin.Position spawn(String player) { check(); return game.spawn(player); }
        public boolean travel(String player, ServerPlugin.Position at) {
            check();
            return !voting && game.travel(player, at);
        }
        public boolean deliver(String player, List<ServerPlugin.Grant> items) {
            check();
            return !voting && game.deliver(player, new ArrayList<>(items));
        }
        public ServerPlugin.Position position(String player) { check(); return game.position(player); }
        public int dimension(String player) { check(); return game.dimension(player); }
        public int block(int dim, int x, int y, int z) { check(); return game.block(dim, x, y, z); }
        public boolean setBlock(int dim, int x, int y, int z, int block, int meta) {
            check();
            return !voting && game.setBlock(id, dim, x, y, z, block, meta);
        }
    }

    private static final class Task implements Comparable<Task> {
        final Slot slot;
        final long due, order;
        final Runnable body;
        Task(Slot slot, long due, long order, Runnable body) {
            this.slot = slot;
            this.due = due;
            this.order = order;
            this.body = body;
        }
        public int compareTo(Task other) {
            return due == other.due ? Long.compare(order, other.order) : Long.compare(due, other.due);
        }
    }
}
