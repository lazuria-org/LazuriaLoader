package lazuria.mods.stationapi.compat.blocks;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lazuria.mods.stationapi.compat.start.LaunchFindings;

/**
 * Registers in StationAPI's registries the blocks, items and stats classic mods made. StationAPI
 * reserves a registry entry when a block, item or stat is constructed and freezes its registries
 * once every entry has a name; ModLoader's mods and ModLoader itself construct theirs without one, so
 * the freeze would refuse them. Each such entry left without a name when ModLoader has started gets
 * {@code modloader:<kind>_<raw id>}, the raw id the game gave it, as Apron names them. The numbers, and each
 * one a classic entry asks for that another name holds, go to the resolver's classic record
 * ({@link StationIds#classic}) before a conflict stops the game. Read through reflection: the loader does not
 * link against StationAPI.
 */
public final class ClassicEntries {
    private static final String API = "net.modificationstation.stationapi.api.";
    private static final String BLOCK_ID = "f_84602679";
    private static final String ITEM_ID = "f_57562535";
    private static final String BLOCK = "net.minecraft.unmapped.C_81592558";
    private static final String ITEM = "net.minecraft.unmapped.C_98888256";
    private static final String BLOCKS = "f_44428008";
    private static final String ITEMS = "f_38445253";

    private ClassicEntries() {
    }

    /** Names each unnamed reserved entry of StationAPI's registries; returns how many. */
    public static int name(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> registry = Class.forName(API + "registry.Registry", true, loader);
        Class<?> simple = Class.forName(API + "registry.SimpleRegistry", true, loader);
        Class<?> identifier = Class.forName(API + "util.Identifier", true, loader);
        Class<?> namespace = Class.forName(API + "util.Namespace", true, loader);
        Object modloader = namespace.getMethod("of", String.class).invoke(null, "modloader");
        Method id = namespace.getMethod("id", String.class);
        Method getId = registry.getMethod("getId", Object.class);
        Method register = registry.getMethod("register", registry, int.class, identifier, Object.class);
        Field intrusive = simple.getDeclaredField("intrusiveValueToEntry");
        intrusive.setAccessible(true);
        Iterable<?> all = (Iterable<?>) Class.forName(API + "registry.Registries", true, loader).getField("REGISTRIES")
                .get(null);
        int named = 0;
        List<String> record = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        for (Object each : all) {
            Map<?, ?> reserved = simple.isInstance(each) ? (Map<?, ?>) intrusive.get(each) : null;
            if (reserved == null) {
                continue;
            }
            String kind = kind(each);
            List<Object> keys = new ArrayList<>(reserved.keySet());
            // the entry the game's table holds names its number first: a classic mod that put its own item on
            // its block's number (BuildCraft's engines) replaced the item ModLoader made, as the game sees it
            Object[] table = table(kind, loader);
            keys.sort(java.util.Comparator.comparing(key -> !indexed(kind, table, key)));
            for (Object key : keys) {
                // StationAPI's loading thread may still be reserving an entry when the keys were copied
                Object reference = reserved.get(key);
                Object rawId = reference == null ? null : rawId(reference);
                if (key == null || rawId == null || getId.invoke(each, key) != null) {
                    continue;
                }
                Integer given = given(kind, key);
                if (given != null && !given.equals(rawId)) {
                    // ID Resolver gave the entry another number after StationAPI reserved the one it asked for:
                    // the entry's own reference (the block keeps it) is reserved for the given one instead
                    reserve(reference, given);
                    rawId = given;
                }
                String held = StationIds.held(each, rawId, loader);
                if (held != null && held.startsWith("modloader:")) {
                    // two classic entries on one number: the classic game sorts them out as before, and
                    // StationAPI's registry keeps the first (an unbound holder would stop its freeze)
                    reserved.remove(key);
                    continue;
                }
                if (held != null) {
                    conflicts.add("ids.conflict " + kind + " " + rawId + ": a classic mod asks for the number " + held
                            + " holds (" + key.getClass().getName() + ")");
                    record.add("conflict " + kind + " " + rawId + " " + held);
                    continue;
                }
                register.invoke(null, each, rawId, id.invoke(modloader, kind + "_" + rawId), key);
                record.add(kind + " " + rawId);
                named++;
            }
        }
        StationIds.classic(record);
        if (!conflicts.isEmpty()) {
            conflicts.forEach(LaunchFindings::recordFinding);
            throw new IllegalStateException(String.join("; ", conflicts));
        }
        return named;
    }

    /**
     * The number the game indexes a classic block or item by once it is made ({@code Block.id}, {@code Item.id}),
     * or null for another kind.
     */
    private static Integer given(String kind, Object entry) throws ReflectiveOperationException {
        String field = kind.equals("block") ? BLOCK_ID : kind.equals("item") ? ITEM_ID : null;
        if (field == null) {
            return null;
        }
        try {
            return entry.getClass().getField(field).getInt(entry);
        } catch (NoSuchFieldException absent) {
            return null;
        }
    }

    /** The game's block or item table, or null for another kind. */
    private static Object[] table(String kind, ClassLoader loader) throws ReflectiveOperationException {
        String[] owner = kind.equals("block") ? new String[] {BLOCK, BLOCKS} : kind.equals("item")
                ? new String[] {ITEM, ITEMS} : null;
        return owner == null ? null : (Object[]) Class.forName(owner[0], false, loader).getField(owner[1]).get(null);
    }

    /** Whether the game's table holds the entry at the number it is indexed by. */
    private static boolean indexed(String kind, Object[] table, Object entry) {
        if (table == null || entry == null) {
            return false;
        }
        try {
            Integer id = given(kind, entry);
            return id != null && id >= 0 && id < table.length && table[id] == entry;
        } catch (ReflectiveOperationException unreadable) {
            return false;
        }
    }

    /** Reserves another raw id for an entry's reference: the one the game indexes the entry by. */
    private static void reserve(Object reference, int rawId) throws ReflectiveOperationException {
        for (Class<?> type = reference.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("reservedRawId");
                field.setAccessible(true);
                field.setInt(reference, rawId);
                return;
            } catch (NoSuchFieldException absent) {
                // a superclass may hold it
            }
        }
        throw new NoSuchFieldException("reservedRawId of " + reference.getClass().getName());
    }

    /** The reserved raw id of an entry, or null when it reserved none. */
    private static Object rawId(Object reference) throws ReflectiveOperationException {
        for (Class<?> type = reference.getClass(); type != null; type = type.getSuperclass()) {
            for (Method method : type.getDeclaredMethods()) {
                if (method.getName().equals("reservedRawId") && method.getParameterCount() == 0) {
                    method.setAccessible(true);
                    return method.invoke(reference);
                }
            }
        }
        return null;
    }

    /** {@code block}, {@code item}, {@code stat}: the registry class's name without "Registry". */
    private static String kind(Object registry) {
        for (Class<?> type = registry.getClass(); type != null; type = type.getSuperclass()) {
            String name = type.getSimpleName().toLowerCase(Locale.ROOT).replace("registry", "");
            if (!name.isEmpty() && !name.equals("simple")) {
                return name;
            }
        }
        return "entry";
    }
}
