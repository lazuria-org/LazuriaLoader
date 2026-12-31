package lazuria.launch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The player's choices the resolver reads from {@code lazuria.toml} before the loader's own configuration is
 * read: {@code [mods.prefer]}, the ecosystem whose copy of a mod runs ({@code ic2 = "1.2.5"}), and
 * {@code [recipes] first}, the mods whose recipe wins a clash ({@code first = ["ic2", "buildcraft"]}), and
 * {@code [host] join}, whether this client joins hosts, and {@code [mods.over]}, the jar-mods one goes over
 * ({@code "Arrows.zip" = "BetterThanWolves.zip"}, or a list). A key of
 * another table is left to the loader's configuration.
 */
final class ResolvePrefs {
    final Map<String, String> prefer = new TreeMap<>();
    final List<String> recipesFirst = new ArrayList<>();
    /** A jar-mod's file to the files of those it goes over ({@link JarModOrder}). */
    final Map<String, List<String>> over = new TreeMap<>();
    /** A client that joins hosts ({@code [host] join}, {@code lazuria.host.join}): its host settles a copy. */
    boolean join = "on".equals(System.getProperty("lazuria.host.join"));
    private String joinTls;

    String joinTls(Path gameDir) throws IOException {
        String override = System.getProperty("lazuria.host.join-tls");
        if (override != null) return override;
        if (joinTls != null) return joinTls;
        Path file = gameDir.resolve("config/lazuria-loader.properties");
        java.util.Properties properties = new java.util.Properties();
        if (Files.isRegularFile(file)) {
            try (java.io.InputStream in = Files.newInputStream(file)) {
                properties.load(in);
            }
        }
        return properties.getProperty("host.join-tls", "auto");
    }

    private ResolvePrefs() {
    }

    static ResolvePrefs read(Path gameDir) throws IOException {
        ResolvePrefs out = new ResolvePrefs();
        Path file = gameDir.resolve("lazuria.toml");
        if (!Files.isRegularFile(file)) {
            return out;
        }
        String table = "";
        for (String raw : lazuria.launch.inputs.SettingsText.lines(file)) {
            String line = raw.trim();
            if (line.startsWith("[") && line.endsWith("]")) {
                table = line.substring(1, line.length() - 1).trim();
                continue;
            }
            int eq = line.indexOf('=');
            if (line.isEmpty() || line.startsWith("#") || eq < 0) {
                continue;
            }
            String key = unquote(line.substring(0, eq).trim());
            String value = line.substring(eq + 1).trim();
            if (table.equals("host") && key.equals("join")) {
                out.join |= unquote(value).equals("true") || unquote(value).equals("on");
            } else if (table.equals("host") && key.equals("join_tls")) {
                out.joinTls = unquote(value);
            } else if (table.equals("mods.prefer")) {
                out.prefer.put(key, unquote(value));
            } else if (table.equals("recipes") && key.equals("first")) {
                out.recipesFirst.addAll(items(value));
            } else if (table.equals("mods.over")) {
                out.over.put(key, items(value));
            }
        }
        return out;
    }

    static List<String> items(String value) {
        List<String> out = new ArrayList<>();
        for (String item : value.replaceAll("^\\[|\\]$", "").split(",")) {
            if (!item.trim().isEmpty()) {
                out.add(unquote(item.trim()));
            }
        }
        return out;
    }

    private static String unquote(String text) {
        String value = text.replaceAll("\\s+#.*$", "").trim();
        return value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")
                ? value.substring(1, value.length() - 1) : value;
    }
}
