package lazuria.multiplayer.game.console;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Who may join and who may run commands, in the original server's files and format (one lower-case
 * name or address per line): {@code ops.txt}, {@code white-list.txt}, {@code banned-players.txt},
 * {@code banned-ips.txt}. Whether the white list is enforced is kept in {@code lazuria-host.properties}.
 */
public final class AccessLists {
    final Set<String> ops;
    final Set<String> whitelist;
    final Set<String> bannedNames;
    final Set<String> bannedAddresses;
    private final Path dir;
    boolean whitelistOn;

    /** {@code host.whitelist_live}: {@code whitelist on|off} applies at once. */
    private final boolean live;

    public AccessLists(Path dir, boolean whiteList, boolean live) throws IOException {
        this.dir = dir;
        this.live = live;
        if (read("lazuria-host.properties").contains("white-list=true") && !whiteList) {
            throw new IOException("lazuria-host.properties turns the white list on, but that setting moved to "
                    + "server.properties (white-list=true); move it there and delete lazuria-host.properties");
        }
        ops = read("ops.txt");
        whitelist = read("white-list.txt");
        bannedNames = read("banned-players.txt");
        bannedAddresses = read("banned-ips.txt");
        whitelistOn = whiteList;
    }

    private Set<String> read(String name) {
        Set<String> out = new LinkedHashSet<>();
        Path file = dir.resolve(name);
        try {
            if (Files.isRegularFile(file)) {
                for (String line : lazuria.launch.inputs.SettingsText.lines(file)) {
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
    }

    /** {@code whitelist reload}: the white list as the file now says. */
    void reload() {
        whitelist.clear();
        whitelist.addAll(read("white-list.txt"));
    }

    /**
     * {@code whitelist on|off}: the official server sets the key and writes server.properties back; the
     * list it enforces is the one it started with, until it restarts (rule {@code whitelist.at-start}).
     * {@code host.whitelist_live} applies it at once instead.
     */
    void whitelist(boolean on) {
        if (live) {
            whitelistOn = on;
        }
        lazuria.api.Environment env = lazuria.core.config.ConfiguredEnvironment.active();
        if (env instanceof lazuria.core.config.ConfiguredEnvironment) {
            lazuria.core.config.ServerPropertiesFile file =
                    ((lazuria.core.config.ConfiguredEnvironment) env).serverProperties();
            if (file != null) {
                file.set("white-list", String.valueOf(on));
            }
        }
    }

    private void write(String name, java.util.Collection<String> lines) {
        try {
            Files.write(dir.resolve(name), lines, StandardCharsets.UTF_8);
        } catch (IOException error) {
            System.out.println("[host] cannot write " + name + ": " + error);
        }
    }

    /** How many names may run commands. */
    public int operators() {
        return ops.size();
    }

    public boolean reserved(String name) { return op(name) || whitelist.contains(name.toLowerCase()); }

    public boolean op(String name) {
        return ops.contains(name.toLowerCase());
    }

    /** Why a login is refused, in the original server's words, or {@code null}. */
    public String refusal(String name, String address) {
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
