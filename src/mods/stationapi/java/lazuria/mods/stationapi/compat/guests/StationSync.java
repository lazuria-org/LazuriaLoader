package lazuria.mods.stationapi.compat.guests;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import lazuria.api.AdapterContext;
import lazuria.mods.stationapi.compat.blocks.StationIds;

/**
 * StationAPI's registry numbering, played by a host's guests (docs/resolver/README.md, "Host and guest").
 * StationAPI numbers some entries in the order mods hand them over, which two processes need not share (Microblocks'
 * items, NyaLib's fluids), so a guest's own numbering can differ from its host's. The host's id tables carry each
 * registry StationAPI syncs and marks modded, one {@code station <registry> <entry> <raw id>} line per entry, as
 * StationAPI's own server sends them to its clients. A guest renumbers its registries to the host's lines with
 * StationAPI's client remap before the first chunk arrives, so the numbers in chunks and packets name the host's
 * entries; its own lines are then the host's, or it leaves naming the first that differs. Read through reflection:
 * the loader does not link against StationAPI.
 */
public final class StationSync {
    /** Fired on the client with the host's id tables, the game's class loader and the connection; the result is an error, or null. */
    static final String APPLY = "hosting.host-ids";
    /** Fired with the game's class loader; the result is this process's lines. */
    static final String LINES = "hosting.id-lines";
    private static final String API = "net.modificationstation.stationapi.api.";
    private static final String PREFIX = "station ";
    private static final String STATS = "stationapi:stats";
    private static final String CLASSIC = "modloader:";

    private StationSync() {
    }

    /** Listens for the host's id tables and for this process's lines, when StationAPI is bridged. */
    public static void listen(AdapterContext context) {
        context.events().on(LINES, 0, e -> e.result(lines((ClassLoader) e.arg(0))));
        context.events().on(APPLY, 0, e -> {
            ClassLoader loader = (ClassLoader) e.arg(1);
            java.util.Set<String> before = new java.util.HashSet<>(java.util.Arrays.asList(lines(loader).split("\n")));
            String error = apply(loader, (String) e.arg(0));
            GuestWorlds.joined(error == null && ((String) e.arg(0)).contains(PREFIX) ? e.arg(2) : null);
            if (error != null) {
                error += "; entries this guest lacks: " + missing(before, (String) e.arg(0));
            } else {
                try {
                    StationIds.renumbered(loader);
                } catch (ReflectiveOperationException failure) {
                    error = "the renumbered entries could not be read: " + failure;
                }
            }
            int moved = 0;
            for (String line : lines(loader).split("\n")) {
                moved += before.contains(line) ? 0 : 1;
            }
            context.diagnostics().log(lazuria.api.Severity.INFO, error != null ? error
                    : "took the host's StationAPI numbering: " + moved + " entries renumbered");
            String lacked = error == null ? "" : mods(before, (String) e.arg(0));
            e.result(lacked.isEmpty() ? error : "missing here: " + lacked); // a screen's one line; the log has the rest
        });
    }

    /**
     * A classic-named stat: named by its number, which a StationAPI item's stat takes from the item's number in this
     * process; two processes number such items apart, so the stat is left to each.
     */
    private static boolean perProcessStat(Object registryId, Object id) {
        return registryId.toString().equals(STATS) && id.toString().startsWith(CLASSIC);
    }

    /** The first 8 of the host's entries ({@code <registry> <entry>}) this process's lines do not name. */
    private static String missing(java.util.Set<String> own, String host) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String line : own) {
            names.add(line.substring(0, Math.max(0, line.lastIndexOf(' '))));
        }
        List<String> out = new ArrayList<>();
        for (String line : host.split("\n")) {
            String name = line.substring(0, Math.max(0, line.lastIndexOf(' ')));
            if (line.startsWith(PREFIX) && !names.contains(name) && out.size() < 8) {
                out.add(name.substring(PREFIX.length()));
            }
        }
        return String.join(", ", out);
    }

    /** The mods (the entries' namespaces) whose entries the host has and this process's lines do not name. */
    public static String mods(java.util.Set<String> own, String host) {
        java.util.Set<String> names = new java.util.HashSet<>();
        for (String line : own) {
            names.add(line.substring(0, Math.max(0, line.lastIndexOf(' '))));
        }
        TreeSet<String> out = new TreeSet<>();
        for (String line : host.split("\n")) {
            String[] part = line.split(" ");
            if (line.startsWith(PREFIX) && part.length == 4 && !names.contains(PREFIX + part[1] + " " + part[2])) {
                out.add(part[2].substring(0, Math.max(0, part[2].indexOf(':'))));
            }
        }
        return String.join(", ", out);
    }

    /** The synced, modded registries' entries as lines, sorted; empty before StationAPI has started. */
    static String lines(ClassLoader loader) {
        try {
            TreeSet<String> out = new TreeSet<>();
            for (Map.Entry<Object, Map<Object, Integer>> registry : numbering(loader).entrySet()) {
                for (Map.Entry<Object, Integer> entry : registry.getValue().entrySet()) {
                    out.add(PREFIX + registry.getKey() + " " + entry.getKey() + " " + entry.getValue());
                }
            }
            StringBuilder text = new StringBuilder();
            for (String line : out) {
                text.append(line).append('\n');
            }
            return text.toString();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("stationapi registries: " + error, error);
        }
    }

    /** No registry numbers an entry higher: it keeps its entries in a list as long as the highest number. */
    private static final int HIGHEST = 1 << 20;
    /** But the game's own statistics, which it numbers from 16,777,216 on by what they count. */
    private static final int HIGHEST_STAT = 1 << 25;

    /** The number of a line, or -1 for one no registry gives: a host's word made a list of two thousand million places. */
    public static int number(String registry, String written) {
        try {
            int number = Integer.parseInt(written);
            return number > (registry.equals(STATS) ? HIGHEST_STAT : HIGHEST) ? -1 : Math.max(-1, number);
        } catch (NumberFormatException none) {
            return -1;
        }
    }

    /** Renumbers this client's registries to the host's lines; null when done or when the host sent none. */
    static String apply(ClassLoader loader, String host) {
        try {
            Method parse = Class.forName(API + "util.Identifier", true, loader).getMethod("tryParse", String.class);
            Class<?> outer = Class.forName("it.unimi.dsi.fastutil.objects.Reference2ReferenceLinkedOpenHashMap", true, loader);
            Class<?> inner = Class.forName("it.unimi.dsi.fastutil.objects.Reference2IntLinkedOpenHashMap", true, loader);
            @SuppressWarnings("unchecked")
            Map<Object, Object> map = (Map<Object, Object>) outer.getConstructor().newInstance();
            for (String line : host.split("\n")) {
                String[] part = line.split(" ");
                if (!line.startsWith(PREFIX) || part.length != 4) {
                    continue;
                }
                Object registry = parse.invoke(null, part[1]);
                Object entry = parse.invoke(null, part[2]);
                int number = number(part[1], part[3]);
                if (registry == null || entry == null || number < 0) {
                    return "this host's StationAPI numbering has a line no registry writes";
                }
                if (!map.containsKey(registry)) {
                    map.put(registry, inner.getConstructor().newInstance());
                }
                @SuppressWarnings("unchecked")
                Map<Object, Integer> entries = (Map<Object, Integer>) map.get(registry);
                entries.put(entry, number);
            }
            if (map.isEmpty()) {
                return null;
            }
            Class<?> mode = Class.forName(API + "registry.RemappableRegistry$RemapMode", true, loader);
            Class.forName("net.modificationstation.stationapi.impl.registry.sync.RegistrySyncManager", true, loader)
                    .getMethod("apply", Map.class, mode).invoke(null, map, mode.getField("REMOTE").get(null));
            return null;
        } catch (java.lang.reflect.InvocationTargetException error) {
            return "StationAPI could not take this host's numbering: " + error.getCause();
        } catch (ReflectiveOperationException error) {
            return "StationAPI could not take this host's numbering: " + error;
        }
    }

    /** Registry id to entry id to raw id, for the registries StationAPI syncs and marks modded. */
    private static Map<Object, Map<Object, Integer>> numbering(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> registryType = Class.forName(API + "registry.Registry", true, loader);
        Class<?> remappable = Class.forName(API + "registry.RemappableRegistry", true, loader);
        Class<?> holderType = Class.forName(API + "event.registry.RegistryAttributeHolder", true, loader);
        Class<?> attribute = Class.forName(API + "event.registry.RegistryAttribute", true, loader);
        Class<?> keyType = Class.forName(API + "registry.RegistryKey", true, loader);
        Method holder = holderType.getMethod("get", keyType);
        Method has = holderType.getMethod("hasAttribute", attribute);
        Object synced = attribute.getField("SYNCED").get(null);
        Object modded = attribute.getField("MODDED").get(null);
        Method getId = registryType.getMethod("getId", Object.class);
        Method getRawId = registryType.getMethod("getRawId", Object.class);
        Object registries = Class.forName(API + "registry.Registries", true, loader).getField("REGISTRIES").get(null);
        Map<Object, Map<Object, Integer>> out = new java.util.LinkedHashMap<>();
        List<Object> ids = new ArrayList<>((java.util.Collection<?>) registryType.getMethod("getIds").invoke(registries));
        for (Object registryId : ids) {
            Object registry = registryType.getMethod("get", registryId.getClass()).invoke(registries, registryId);
            Object attributes = registry == null ? null : holder.invoke(null, registryType.getMethod("getKey").invoke(registry));
            if (attributes == null || !remappable.isInstance(registry) || !(Boolean) has.invoke(attributes, synced)
                    || !(Boolean) has.invoke(attributes, modded)) {
                continue;
            }
            Map<Object, Integer> entries = new java.util.LinkedHashMap<>();
            for (Object value : (Iterable<?>) registry) {
                Object id = getId.invoke(registry, value);
                if (id != null && !perProcessStat(registryId, id)) {
                    entries.put(id, (Integer) getRawId.invoke(registry, value));
                }
            }
            out.put(registryId, entries);
        }
        return out;
    }
}
