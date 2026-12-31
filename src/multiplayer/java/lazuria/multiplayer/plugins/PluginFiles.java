package lazuria.multiplayer.plugins;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.jar.Manifest;
import java.util.stream.Stream;
import lazuria.multiplayer.plugins.api.ServerPlugin;

/** A private loader for each native plugin. Bukkit shares one optional loader for its public types. */
final class PluginFiles {
    private final PluginRuntime runtime;
    private final Path folder;
    private final Path bridges;

    PluginFiles(PluginRuntime runtime, Path root) {
        this.runtime = runtime;
        folder = root.resolve("plugins");
        bridges = root.resolve("bridges");
    }

    void load(boolean guards) throws Exception {
        Files.createDirectories(folder);
        List<Path> jars = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            files.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().toLowerCase(Locale.ROOT)
                    .endsWith(".jar")).sorted().forEachOrdered(jars::add);
        }
        if (guards != !jars.isEmpty()) {
            throw new IOException("Plugin folder and world hooks disagree. Stop the host before changing " + folder);
        }
        List<Path> bukkit = new ArrayList<>();
        for (Path file : jars) {
            try (JarFile jar = new JarFile(file.toFile())) {
                if (jar.getEntry("fabric.mod.json") != null) {
                    throw new IOException(file + " is a Fabric/Babric mod. Move it to mods/.");
                }
                if (jar.getEntry("plugin.yml") != null) {
                    BukkitAudit.inspect(jar).requirePublic(file.toString());
                    bukkit.add(file);
                    continue;
                }
                Manifest manifest = jar.getManifest();
                String id = manifest == null ? null : manifest.getMainAttributes().getValue("Lazuria-Id");
                String main = manifest == null ? null : manifest.getMainAttributes().getValue("Lazuria-Plugin");
                if (id == null || main == null || !id.matches("[a-z0-9_-]{1,64}") || id.equals("bukkit")) {
                    throw new IOException(file + " needs Lazuria-Id and Lazuria-Plugin or plugin.yml");
                }
                open(id, main, new URL[] {file.toUri().toURL()}, Files.createDirectories(folder.resolve(id)));
            }
        }
        if (!bukkit.isEmpty()) {
            Path code = bridges.resolve("lazuria-bukkit.jar");
            Path api = bridges.resolve("poseidon.jar");
            if (!Files.isRegularFile(code) || !Files.isRegularFile(api)) {
                throw new IOException("Bukkit plugin " + bukkit.get(0) + " needs bridges/lazuria-bukkit.jar and bridges/poseidon.jar");
            }
            open("bukkit", "lazuria.tools.bukkit.BukkitBridge",
                    new URL[] {code.toUri().toURL(), api.toUri().toURL()}, folder);
        }
    }

    private void open(String id, String name, URL[] urls, Path data) throws Exception {
        URLClassLoader loader = new URLClassLoader(urls, ServerPlugin.class.getClassLoader());
        try {
            Class<? extends ServerPlugin> type = loader.loadClass(name).asSubclass(ServerPlugin.class);
            if (type.getClassLoader() != loader) throw new IOException("Plugin main must be in " + urls[0]);
            runtime.add(id, data, type.getDeclaredConstructor().newInstance(), loader);
        } catch (Exception | LinkageError failure) {
            loader.close();
            throw failure;
        }
    }
}
