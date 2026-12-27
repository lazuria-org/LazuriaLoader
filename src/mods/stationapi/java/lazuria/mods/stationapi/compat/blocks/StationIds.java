package lazuria.mods.stationapi.compat.blocks;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.mods.stationapi.compat.start.LaunchFindings;
import lazuria.mods.stationapi.compat.start.StartEnd;
import lazuria.mods.stationapi.compat.worlds.DimensionOwners;

/**
 * The resolver's record of the numbers StationAPI's registries hold once the classic mods have registered
 * (docs/resolver/ids.md, "Ids"): each block and item by its name, StationAPI's mods' and the classic mods'
 * ({@code modloader:<kind>_<id>}), and each mod dimension by its owner ({@link DimensionOwners}) once the game's
 * start ends. A classic block numbered in StationAPI's range (256 and above) that the plan does not reserve
 * ({@link StationReserved}) is logged as {@code ids.unreserved}; a classic entry on a number a StationAPI name holds
 * ({@link #held}) is a named conflict. The record goes to {@code resolver-ids.txt} and, as
 * {@code ids <kind> <id> <name>} lines, into what a host sends its guests, so a guest whose StationAPI numbered a
 * name otherwise leaves. Without the launch's record file nothing is written.
 */
public final class StationIds {
    private static final String API = "net.modificationstation.stationapi.api.";
    private static final String RECORD = "lazuria.resolve.ids";
    private static final String CLASSIC = "lazuria.resolve.classic";
    private static final String AGREEMENT = "lazuria.resolve.agreement";
    private static final int STATION_BLOCKS = 256;

    private StationIds() {
    }

    /** Records the block and item registries. */
    public static void record(ClassLoader loader) throws ReflectiveOperationException, IOException {
        String file = System.getProperty(RECORD);
        if (file == null) {
            return;
        }
        StringBuilder unreserved = new StringBuilder();
        Map<String, String> lines = numbers(loader, unreserved);
        write(file, lines);
        if (unreserved.length() > 0) {
            // StationAPI numbered nothing there this start (a name on it is refused at registration), but a
            // world StationAPI saved earlier may number one of its blocks there: ids.unreserved, not refused
            LaunchFindings.recordFinding("ids.unreserved classic blocks in StationAPI's range 256-: " + unreserved);
        }
    }

    /** The block and item registries' entries outside the game's own, as {@code <kind> <number> <name>}. */
    private static Map<String, String> numbers(ClassLoader loader, StringBuilder unreserved)
            throws ReflectiveOperationException {
        Map<String, String> lines = new TreeMap<>();
        for (String kind : new String[] {"block", "item"}) {
            Object registry = registry(loader, kind);
            Class<?> type = Class.forName(API + "registry.Registry", true, loader);
            Method get = type.getMethod("get", Class.forName(API + "util.Identifier", true, loader));
            Method raw = type.getMethod("getRawId", Object.class);
            for (Object id : (Iterable<?>) type.getMethod("getIds").invoke(registry)) {
                String name = id.toString();
                if (name.startsWith("minecraft:")) {
                    continue;
                }
                int number = (Integer) raw.invoke(registry, get.invoke(registry, id));
                lines.put(String.format("%s %06d", kind, number), kind + " " + number + " " + name);
                if (kind.equals("block") && name.startsWith("modloader:") && number >= STATION_BLOCKS
                        && !StationReserved.reservedBlock(number)) {
                    unreserved.append(unreserved.length() == 0 ? "" : " ").append(number);
                }
            }
        }
        return lines;
    }

    /**
     * After a guest took the host's StationAPI numbering, the block and item lines it compares with the host's are
     * its renumbered entries: two processes may number entries apart before (fluids registered in another order).
     */
    public static void renumbered(ClassLoader loader) throws ReflectiveOperationException {
        if (System.getProperty(RECORD) == null) {
            return;
        }
        StringBuilder agreement = new StringBuilder();
        for (String line : System.getProperty(AGREEMENT, "").split("\n")) {
            boolean station = (line.startsWith("ids block ") || line.startsWith("ids item "))
                    && !line.contains(" bridge-1.2.5:");
            if (!line.isEmpty() && !station) {
                agreement.append(line).append('\n');
            }
        }
        for (String line : numbers(loader, new StringBuilder()).values()) {
            agreement.append("ids ").append(line).append('\n');
        }
        System.setProperty(AGREEMENT, agreement.toString());
    }

    /**
     * Records each mod dimension by its owner ({@link DimensionOwners}); fails naming each conflict. Called where
     * the game's start ends ({@link StartEnd}), once StationAPI has registered its dimensions: its dimension
     * registry is not touched before, so its registries' freeze does not take it in empty.
     */
    public static void dimensions(ClassLoader loader) throws ReflectiveOperationException, IOException {
        String file = System.getProperty(RECORD);
        if (file == null) {
            return;
        }
        Map<String, String> lines = new TreeMap<>();
        List<String> conflicts = new ArrayList<>();
        DimensionOwners.record(loader, lines, conflicts);
        write(file, lines);
        if (!conflicts.isEmpty()) {
            conflicts.forEach(LaunchFindings::recordFinding);
            throw new IllegalStateException("ids.conflict " + String.join("; ", conflicts));
        }
    }

    /** Appends the lines to the record and to what the host sends its guests. */
    private static void write(String file, Map<String, String> lines) throws IOException {
        StringBuilder text = new StringBuilder();
        for (String line : lines.values()) {
            text.append(line).append('\n');
        }
        Files.write(Paths.get(file), text.toString().getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
        StringBuilder agreement = new StringBuilder(System.getProperty(AGREEMENT, ""));
        for (String line : lines.values()) {
            agreement.append("ids ").append(line).append('\n');
        }
        System.setProperty(AGREEMENT, agreement.toString());
    }

    /**
     * The name holding the number a classic entry asks for in that registry, when it is not the game's, else null:
     * two owners would share one number, and the world would save the one under the other's name. A classic mod
     * that replaces a game block or item takes its number, as without StationAPI.
     */
    static String held(Object registry, Object rawId, ClassLoader loader) throws ReflectiveOperationException {
        Class<?> type = Class.forName(API + "registry.Registry", true, loader);
        Object held = ((java.util.Optional<?>) type.getMethod("getId", int.class).invoke(registry, rawId)).orElse(null);
        return held == null || held.toString().startsWith("minecraft:") ? null : held.toString();
    }

    /**
     * Writes this launch's classic block and item numbers, and each one a classic entry found held, over the
     * resolver's classic record ({@code resolver-classic-ids.txt}), which the next launch's plan reserves. Without
     * the launch's record file nothing is written.
     */
    static void classic(List<String> lines) {
        String file = System.getProperty(CLASSIC);
        if (file == null) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (line.matches("(conflict )?(block|item) .*")) {
                text.append(line).append('\n');
            }
        }
        try {
            Files.write(Paths.get(file), text.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalStateException("resolver-classic-ids: " + error, error);
        }
    }

    private static Object registry(ClassLoader loader, String kind) throws ReflectiveOperationException {
        String name = kind.equals("block") ? "BlockRegistry" : "ItemRegistry";
        return Class.forName(API + "registry." + name, true, loader).getField("INSTANCE").get(null);
    }
}
