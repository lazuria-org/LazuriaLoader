package lazuli.loader.adapter.host.game;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Who may join and who may run commands, in the original server's files and format (one lower-case
 * name or address per line): {@code ops.txt}, {@code white-list.txt}, {@code banned-players.txt},
 * {@code banned-ips.txt}. Whether the white list is enforced is kept in {@code lazuli-host.properties}.
 */
final class AccessLists {
    final Set<String> ops;
    final Set<String> whitelist;
    final Set<String> bannedNames;
    final Set<String> bannedAddresses;
    private final Path dir;
    boolean whitelistOn;

    AccessLists(Path dir) {
        this.dir = dir;
        ops = read("ops.txt");
        whitelist = read("white-list.txt");
        bannedNames = read("banned-players.txt");
        bannedAddresses = read("banned-ips.txt");
        whitelistOn = read("lazuli-host.properties").contains("white-list=true");
    }

    private Set<String> read(String name) {
        Set<String> out = new LinkedHashSet<>();
        Path file = dir.resolve(name);
        try {
            if (Files.isRegularFile(file)) {
                for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    if (!line.trim().isEmpty()) {
                        out.add(line.trim().toLowerCase());
                    }
                }
            }
        } catch (IOException error) {
            System.out.println("[host] cannot read " + file + ": " + error);
        }
        return out;
    }

    void save() {
        write("ops.txt", ops);
        write("white-list.txt", whitelist);
        write("banned-players.txt", bannedNames);
        write("banned-ips.txt", bannedAddresses);
        List<String> properties = new ArrayList<>();
        properties.add("white-list=" + whitelistOn);
        write("lazuli-host.properties", properties);
    }

    private void write(String name, java.util.Collection<String> lines) {
        try {
            Files.write(dir.resolve(name), lines, StandardCharsets.UTF_8);
        } catch (IOException error) {
            System.out.println("[host] cannot write " + name + ": " + error);
        }
    }

    boolean op(String name) {
        return ops.contains(name.toLowerCase());
    }

    /** Why a login is refused, in the original server's words, or {@code null}. */
    String refusal(String name, String address) {
        String lower = name.toLowerCase();
        if (bannedNames.contains(lower)) {
            return "You are banned from this server!";
        }
        if (bannedAddresses.contains(address)) {
            return "Your IP address is banned from this server!";
        }
        if (whitelistOn && !ops.contains(lower) && !whitelist.contains(lower)) {
            return "You are not white-listed on this server!";
        }
        return null;
    }
}
