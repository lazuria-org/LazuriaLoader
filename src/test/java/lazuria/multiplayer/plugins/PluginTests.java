package lazuria.multiplayer.plugins;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import lazuria.multiplayer.plugins.api.ServerPlugin.Cause;
import lazuria.multiplayer.plugins.api.ServerPlugin.Change;

public final class PluginTests {
    private PluginTests() { }

    private static final class Game implements ServerPlugin.Access {
        final List<String> log = new ArrayList<>();
        public List<String> online() { return Collections.emptyList(); }
        public void tell(String player, String text) { log.add(text); }
        public boolean op(String player) { return false; }
        public ServerPlugin.Position position(String player) { return new ServerPlugin.Position(0, -3, 80, 4); }
        public int dimension(String player) { return 0; }
        public int block(int dim, int x, int y, int z) { return 1; }
        public boolean setBlock(String owner, int dim, int x, int y, int z, int block, int meta) { return true; }
        public List<String> mods() { return Collections.emptyList(); }
        public void log(String text) { log.add(text); }
    }

    private static void expect(boolean ok) { if (!ok) throw new AssertionError(); }

    private static Change edit(Cause cause, String owner, int dim, int x) {
        return new Change(cause, "tile", owner, dim, x, 64, 0, 1, 0, 0);
    }

    public static void testFailureRefusesEditAndTasksKeepGameOrder() throws Exception {
        Game game = new Game();
        PluginRuntime runtime = new PluginRuntime(game);
        List<Integer> order = new ArrayList<>();
        runtime.add("a", Files.createTempDirectory("plugin"), new ServerPlugin() {
            public void enable(Context c) {
                c.schedule(2, () -> order.add(2));
                c.schedule(1, () -> order.add(1));
                c.schedule(2, () -> order.add(3));
            }
            public boolean allow(Change change) { throw new IllegalArgumentException("broken"); }
            public void disable() { order.add(4); }
        }, null);
        expect(!runtime.allow(edit(Cause.EXPLOSION, "", 0, 0)));
        runtime.tick();
        expect(order.equals(Collections.singletonList(1)));
        runtime.tick();
        runtime.close();
        runtime.close();
        expect(order.equals(java.util.Arrays.asList(1, 2, 3, 4)));
    }

    public static void testLatePluginsAndMisplacedModsStopStartup() throws Exception {
        Path root = Files.createTempDirectory("lateplugin");
        Path jar = Files.createDirectory(root.resolve("plugins")).resolve("mod.jar");
        try (java.util.jar.JarOutputStream out = new java.util.jar.JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new java.util.jar.JarEntry("fabric.mod.json"));
            out.closeEntry();
        }
        for (boolean guarded : new boolean[] {false, true}) {
            PluginRuntime runtime = new PluginRuntime(new Game());
            try {
                runtime.start(root, guarded);
                throw new AssertionError();
            } catch (IllegalStateException expected) {
                expect(expected.getMessage().contains(guarded ? "mods/" : "world hooks disagree"));
            }
            expect(!runtime.active());
        }
    }

    public static void testRefuseWrongThread() throws Exception {
        PluginRuntime runtime = new PluginRuntime(new Game());
        java.util.concurrent.atomic.AtomicBoolean refused = new java.util.concurrent.atomic.AtomicBoolean();
        Thread thread = new Thread(() -> {
            try { runtime.tick(); } catch (IllegalStateException e) { refused.set(true); }
        });
        thread.start();
        thread.join();
        expect(refused.get());
        runtime.close();
    }
}
