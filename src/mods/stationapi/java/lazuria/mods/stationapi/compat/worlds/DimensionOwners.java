package lazuria.mods.stationapi.compat.worlds;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Who owns each dimension number when StationAPI and a classic dimension API (Shockah's
 * {@code DimensionBase}, in a classic pack) share the game (docs/resolver/worlds.md, "Dimensions"). A number
 * StationAPI's registry holds for a StationAPI mod (a name outside {@code minecraft:}) is StationAPI's; a
 * number a classic {@code DimensionBase} other than the game's Overworld and Nether holds is the classic
 * mod's; the game's numbers (0, -1, StationAPI's unused Skylands 1) stay with the World a jar-mod replaced,
 * which made that choice before StationAPI came. A number both claim is a named conflict, at the record
 * and again when a world would open it: neither dimension is ever opened as the other.
 */
public final class DimensionOwners {
    private static final String API = "net.modificationstation.stationapi.api.";

    private DimensionOwners() {
    }

    /**
     * The provider StationAPI's lookup gave for a saved dimension, when the number is a StationAPI mod's;
     * null when the copy's own choice stands. Called from a jar-mod's World ({@link DimensionChoice}).
     */
    public static Object station(Object provider, int number) {
        if (provider == null) {
            return null;
        }
        ClassLoader loader = DimensionOwners.class.getClassLoader();
        try {
            String station = stationDimensions(loader).get(number);
            if (station == null) {
                return null;
            }
            String classic = classicDimensions(loader).get(number);
            if (classic != null) {
                throw new IllegalStateException(conflict(number, classic, station));
            }
            return provider;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("dimension owners unreadable: " + error, error);
        }
    }

    /** Adds the record's {@code dimension <number> <name>} lines and each conflict. */
    public static void record(ClassLoader loader, Map<String, String> lines, List<String> conflicts)
            throws ReflectiveOperationException {
        Map<Integer, String> station = stationDimensions(loader);
        Map<Integer, String> classic = classicDimensions(loader);
        for (Map.Entry<Integer, String> each : station.entrySet()) {
            lines.put(String.format("dimension %06d s", each.getKey()), "dimension " + each.getKey() + " "
                    + each.getValue());
            if (classic.containsKey(each.getKey())) {
                conflicts.add(conflict(each.getKey(), classic.get(each.getKey()), each.getValue()).substring(13));
            }
        }
        for (Map.Entry<Integer, String> each : classic.entrySet()) {
            lines.put(String.format("dimension %06d c", each.getKey()), "dimension " + each.getKey() + " "
                    + each.getValue());
        }
    }

    /** StationAPI's mods' dimensions by number: StationAPI's registry without the game's names. */
    static Map<Integer, String> stationDimensions(ClassLoader loader) throws ReflectiveOperationException {
        Map<Integer, String> out = new TreeMap<>();
        Class<?> registryType;
        try {
            registryType = Class.forName(API + "registry.DimensionRegistry", true, loader);
        } catch (ClassNotFoundException absent) {
            return out;
        }
        Object registry = registryType.getField("INSTANCE").get(null);
        Class<?> type = Class.forName(API + "registry.Registry", true, loader);
        Method get = type.getMethod("get", Class.forName(API + "util.Identifier", true, loader));
        for (Object id : (Iterable<?>) type.getMethod("getIds").invoke(registry)) {
            Object container = get.invoke(registry, id);
            if (container != null && !id.toString().startsWith("minecraft:")) {
                out.put((Integer) container.getClass().getMethod("getLegacyID").invoke(container), id.toString());
            }
        }
        return out;
    }

    /** The classic dimension API's dimensions by number, without the game's Overworld and Nether. */
    static Map<Integer, String> classicDimensions(ClassLoader loader) throws ReflectiveOperationException {
        Map<Integer, String> out = new TreeMap<>();
        Class<?> base;
        try {
            base = Class.forName("DimensionBase", true, loader);
        } catch (ClassNotFoundException absent) {
            return out;
        }
        for (Object dimension : (Iterable<?>) base.getField("list").get(null)) {
            int number = base.getField("number").getInt(dimension);
            if (number != 0 && number != -1) {
                out.put(number, "modloader:" + dimension.getClass().getName());
            }
        }
        return out;
    }

    private static String conflict(int number, String classic, String station) {
        return "ids.conflict dimension " + number + ": " + classic + " and " + station + " both claim it";
    }
}
