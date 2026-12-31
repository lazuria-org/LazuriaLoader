package lazuria.core.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The keys of {@code lazuria.toml} and the vanilla keys of {@code server.properties}, each with the
 * loader setting it stands for. A vanilla key's setting may also be written in {@code lazuria.toml}
 * for a LAN host (which reads no {@code server.properties}); a dedicated host refuses it there.
 */
public final class ConfigKeys {
    /** One setting: its {@code lazuria.toml} name, the loader key, the TOML type and its vanilla key. */
    public static final class Key {
        public final String toml;
        public final String loader;
        public final String type;
        /** The {@code server.properties} key, or {@code null} for a key that is new. */
        public final String vanilla;
        /** The official server's default for a vanilla key. */
        public final String vanillaDefault;

        Key(String toml, String loader, String type, String vanilla, String vanillaDefault) {
            this.toml = toml;
            this.loader = loader;
            this.type = type;
            this.vanilla = vanilla;
            this.vanillaDefault = vanillaDefault;
        }
    }

    /** Tables whose keys are open: {@code [command_owners]} maps command names to owners. */
    public static final List<String> OPEN_TABLES = Collections.singletonList("command_owners");

    /**
     * Tables the resolver reads at launch, before this configuration ({@code [mods.prefer]}, {@code [recipes]}:
     * docs/resolver/README.md); their keys are left to it.
     */
    public static final List<String> RESOLVER_TABLES = java.util.Arrays.asList("mods", "recipes");

    /**
     * Keys of later official servers' {@code server.properties} that Beta's server does not read,
     * with the {@code lazuria.toml} key that holds the setting here: a dedicated host refuses them.
     */
    public static final Map<String, String> LATER_VANILLA =
            Collections.singletonMap("spawn-protection", "host.spawn_protection");

    private static final Map<String, Key> BY_TOML = new LinkedHashMap<>();

    static {
        // new keys
        add("host.mode", "host.mode", "string");
        add("host.join", "host.join", "on-off");
        add("host.join_tls", "host.join-tls", "string");
        add("host.discover", "host.discover", "on-off");
        add("host.broadcast", "host.broadcast", "on-off");
        add("host.motd", "host.motd", "string");
        add("host.packet", "host.packet", "integer");
        add("host.chunks_per_move", "host.chunks-per-move", "integer");
        add("host.name", "host.name", "string");
        add("host.unload_chunks", "host.unload-chunks", "on-off");
        add("host.load_any_chunk", "host.load-any-chunk", "on-off");
        add("host.stats_every", "host.stats-every", "integer");
        add("host.autosave_every", "host.autosave-every", "integer");
        add("host.spawn_protection", "host.spawn-protection", "integer");
        add("host.mirror_fields", "host.mirror-fields", "on-off");
        add("host.network_from_properties", "host.network-from-properties", "on-off");
        add("host.player_tls", "host.player-tls", "on-off");
        add("host.protect_machine_contents", "host.protect-machine-contents", "on-off");
        add("host.player_auth", "host.player-auth", "on-off");
        add("host.open_registration", "host.open-registration", "on-off");
        add("host.allow_vanilla", "host.allow-vanilla", "on-off");
        add("host.show_riders", "host.show-riders", "on-off");
        add("host.mirror_skip", "host.mirror-skip", "array of string");
        add("host.guest_channels", "host.guest-channels", "array of string");
        add("host.whitelist_live", "host.whitelist-live", "on-off");
        add("ids.extend", "ids.extend", "on-off");
        add("ids.extend_packet", "ids.extend.packet", "integer");
        add("ids.extend_storage", "ids.extend.storage", "string");
        add("ids.remap", "ids.remap", "string");
        add("bridge125.beta_only", "bridge125.beta-only", "on-off");
        add("bridge125.fetch_jar", "bridge125.fetch-jar", "on-off");
        add("commands.guest_commands", "commands.guests", "on-off");
        add("commands.singleplayer", "commands.singleplayer", "on-off");
        add("side_split.once", "side-split.once", "array of string");
        add("side_split.replay", "side-split.replay", "on-off");
        add("rcon.enabled", "rcon.enabled", "on-off");
        add("rcon.port", "rcon.port", "integer");
        add("rcon.password", "rcon.password", "string");
        // vanilla keys, in the official server's reading order
        vanilla("host.bind", "host.bind", "string", "server-ip", "");
        vanilla("host.online_mode", "host.online-mode", "boolean", "online-mode", "true");
        vanilla("host.spawn_animals", "host.spawn-animals", "boolean", "spawn-animals", "true");
        vanilla("host.pvp", "host.pvp", "boolean", "pvp", "true");
        vanilla("host.allow_flight", "host.allow-flight", "boolean", "allow-flight", "false");
        vanilla("host.port", "host.port", "integer", "server-port", "25565");
        vanilla("host.world", "host.world", "string", "level-name", "world");
        vanilla("host.seed", "host.seed", "string", "level-seed", "");
        vanilla("host.spawn_monsters", "host.spawn-monsters", "boolean", "spawn-monsters", "true");
        vanilla("host.allow_nether", "host.allow-nether", "boolean", "allow-nether", "true");
        vanilla("host.view_distance", "host.view-distance", "integer", "view-distance", "10");
        vanilla("host.max_players", "host.max-players", "integer", "max-players", "20");
        vanilla("host.white_list", "host.white-list", "boolean", "white-list", "false");
    }

    private ConfigKeys() {
    }

    private static void add(String toml, String loader, String type) {
        BY_TOML.put(toml, new Key(toml, loader, type, null, null));
    }

    private static void vanilla(String toml, String loader, String type, String vanilla, String fallback) {
        BY_TOML.put(toml, new Key(toml, loader, type, vanilla, fallback));
    }

    public static Key byToml(String key) {
        return BY_TOML.get(key);
    }

    public static Iterable<Key> all() {
        return BY_TOML.values();
    }

    /** The known key closest to a misspelt one, for the error message. */
    public static String nearest(String key) {
        String best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (String known : BY_TOML.keySet()) {
            int d = distance(key, known);
            if (d < bestDistance) {
                bestDistance = d;
                best = known;
            }
        }
        for (Key k : BY_TOML.values()) {
            if (k.vanilla != null && (k.vanilla.equals(key) || k.vanilla.replace('-', '_').equals(lastPart(key)))) {
                return k.toml;
            }
        }
        return best;
    }

    private static String lastPart(String key) {
        return key.substring(key.lastIndexOf('.') + 1);
    }

    private static int distance(String a, String b) {
        int[] row = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            row[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int previous = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int saved = row[j];
                row[j] = Math.min(Math.min(row[j] + 1, row[j - 1] + 1),
                        previous + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                previous = saved;
            }
        }
        return row[b.length()];
    }
}
