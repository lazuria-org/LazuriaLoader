package lazuria.multiplayer.auth;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

/** Names with existing authority or saved data need a human to identify the owner before first registration. */
public final class ReservedNames {
    private final java.util.Map<String, String> spelling = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    public String canonical(String name) { return spelling.getOrDefault(name, name); }
    private final Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

    public ReservedNames(Path root, Path players) throws IOException {
        if (!Files.notExists(players)) {
            try (java.nio.file.DirectoryStream<Path> files = Files.newDirectoryStream(players)) {
                for (Path file : files) {
                    String id = file.getFileName().toString(), name = id.split("[.]", 2)[0];
                    add(name);
                    if (Accounts.name(name) && id.endsWith(".dat")) {
                        String old = spelling.put(name, name);
                        if (old != null && !old.equals(name)) throw new IOException("Ambiguous player files for " + name);
                    }
                }
            }
        }
        for (String file : new String[] {"white-list.txt", "ops.txt", "auth/reserved.txt"}) {
            Path next = root.resolve(file);
            if (!Files.notExists(next)) {
                for (String line : Files.readAllLines(next, StandardCharsets.UTF_8)) add(line.trim());
            }
        }
        for (String key : data(root.resolve("permissions.properties")).stringPropertyNames()) add(key.split("[.]", 2)[0]);
        for (String key : data(root.resolve("plugins/permissions/roles.properties")).stringPropertyNames()) {
            if (key.startsWith("user.")) add(key.substring(5).split("[.]", 2)[0]);
        }
        for (Object owner : data(root.resolve("plugins/claims/claims.properties")).values()) {
            String[] parts = owner.toString().split(":", -1);
            add(parts[0]);
            if (parts.length == 3) for (String member : parts[2].split(",")) add(member);
        }
        for (String key : data(root.resolve("plugins/essentials/places.properties")).stringPropertyNames()) {
            if (key.startsWith("home.")) add(key.substring(5).split("[.]", 2)[0]);
        }
        for (String key : data(root.resolve("plugins/essentials/cooldowns.properties")).stringPropertyNames()) {
            add(key.split("[.]", 2)[0]);
        }
    }

    private static Properties data(Path path) throws IOException {
        Properties result = new Properties();
        if (!Files.notExists(path)) {
            try (Reader in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) { result.load(in); }
        }
        return result;
    }

    private void add(String name) { if (Accounts.name(name)) names.add(name); }
    public boolean contains(String name) { return names.contains(name); }
}
