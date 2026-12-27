package lazuli.loader.tool.worldkit.game;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Predicate;
import lazuli.loader.tool.worldkit.ClassOwners;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Which archive a registered block, item, entity or block entity comes from. A class an archive ships
 * names its archive. A base-game class used for a new id (a plain block or item class a mod builds
 * with its own id) is attributed to the archive whose class holds it in a static field, found by
 * scanning the already loaded classes of every archive. Base-game ids stay with the game.
 */
final class Attribution {
    /** The last block and item ids of the base game (b1.7.3): blocks 0-96, items 256-359, records 2256-2257. */
    private static final int GAME_BLOCKS = 96;
    private final Map<String, String> owners;
    private final Predicate<String> gameClass;
    private final Map<Object, String> holders = new IdentityHashMap<>();
    private int scanned;

    Attribution(Map<String, String> owners, Predicate<String> gameClass) {
        this.owners = owners;
        this.gameClass = gameClass;
    }

    /** The owner label of a class: an archive file name, {@code game}, or {@code game<ARCHIVE}. */
    String ofClass(Class<?> type) {
        String owner = ClassOwners.owner(owners, type.getName(), gameClass);
        return owner == null ? "unknown" : owner;
    }

    String ofBlock(int id, Block block) {
        return of(block, gameBlock(id));
    }

    String ofItem(int id, Item item) {
        return of(item, gameItem(id));
    }

    /** Whether a block id is one of the base game's (a mod that registers it again changes a game block). */
    static boolean gameBlock(int id) {
        return id <= GAME_BLOCKS;
    }

    /** Whether an item id is one of the base game's. */
    static boolean gameItem(int id) {
        return (id >= 256 && id <= 359) || id == 2256 || id == 2257 || id < 256 && id <= GAME_BLOCKS;
    }

    private String of(Object thing, boolean gameId) {
        String owner = ofClass(thing.getClass());
        if (!ClassOwners.mod(owner).equals(ClassOwners.GAME) && !owner.equals("unknown") || gameId) {
            return owner;
        }
        String holder = holders.get(thing);
        return holder != null ? holder : owner;
    }

    /** Scans the static fields of every loaded archive class for blocks and items (once). */
    void scanHolders(ClassLoader loader) {
        Method findLoaded;
        try {
            findLoaded = ClassLoader.class.getDeclaredMethod("findLoadedClass", String.class);
            findLoaded.setAccessible(true);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return;
        }
        for (Map.Entry<String, String> e : owners.entrySet()) {
            if (ClassOwners.mod(e.getValue()).equals(ClassOwners.GAME)) {
                continue;
            }
            try {
                Class<?> type = (Class<?>) findLoaded.invoke(loader, e.getKey());
                if (type != null) {
                    scan(type, e.getValue());
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                // a class that cannot be read holds nothing we can attribute
            }
        }
    }

    private void scan(Class<?> type, String owner) {
        scanned++;
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(null);
                if (value instanceof Object[]) {
                    for (Object o : (Object[]) value) {
                        hold(o, owner);
                    }
                } else {
                    hold(value, owner);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                // unreadable field: skip
            }
        }
    }

    private void hold(Object value, String owner) {
        if ((value instanceof Block || value instanceof Item) && !holders.containsKey(value)) {
            holders.put(value, owner);
        }
    }

    /**
     * Every archive with classes, to the archives (or {@code game}) whose classes its copies replace,
     * with how many.
     */
    Map<String, Map<String, Integer>> replaced() {
        Map<String, Map<String, Integer>> out = new java.util.TreeMap<>();
        for (String label : owners.values()) {
            String loaded = ClassOwners.loaded(label);
            Map<String, Integer> of = out.computeIfAbsent(loaded, k -> new java.util.TreeMap<>());
            String first = ClassOwners.mod(label);
            if (!first.equals(loaded)) {
                of.merge(first, 1, Integer::sum);
                out.computeIfAbsent(first, k -> new java.util.TreeMap<>());
            }
        }
        out.remove(ClassOwners.GAME);
        return out;
    }

    int scannedClasses() {
        return scanned;
    }
}
