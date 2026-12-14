package lazuli.loader.adapter.stationapi.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;
import lazuli.loader.spi.AdapterContext;

/**
 * StationAPI's numbers around the classic ids the resolver's plan reserves (loader/docs/RESOLVER.md, "Ids").
 * StationAPI gives a block or item it numbers itself (a template constructed with its automatic id) the next
 * number its registry has not handed out. With classic numbers reserved (ID Resolver's, above 255 too), the
 * block and item constructors' head asks here first: an automatic id gets the next number the registry has
 * not handed out and the plan does not reserve, so a classic mod that registers later finds its number free.
 * Read through reflection: the loader does not link against StationAPI.
 */
public final class StationReserved {
    private static final String PROPERTY = "lazuli.loader.resolve.reserved.";
    private static final String API = "net.modificationstation.stationapi.api.registry.";
    /** StationAPI's automatic block id, and its automatic item id (the item's, 256 below its number). */
    private static final int AUTO_BLOCK = -1;
    private static final int AUTO_ITEM = -1 - 256;
    private static final Set<Integer> BLOCKS = parse(System.getProperty(PROPERTY + "block", ""));
    private static final Set<Integer> ITEMS = parse(System.getProperty(PROPERTY + "item", ""));

    private StationReserved() {
    }

    /** Listens at the block and item constructors when the plan reserves classic numbers. */
    public static void listen(AdapterContext context) {
        if (!BLOCKS.isEmpty() || !ITEMS.isEmpty()) {
            // a block's item takes its block's number: a block StationAPI numbers skips the reserved items' too
            Set<Integer> both = new TreeSet<>(BLOCKS);
            both.addAll(ITEMS);
            context.events().on("registry.block-id", 10, e -> {
                if ((Integer) e.arg(0) == AUTO_BLOCK) {
                    e.result(nextUnreserved("BlockRegistry", both));
                }
            });
        }
        if (!ITEMS.isEmpty()) {
            context.events().on("registry.item-id", 10, e -> {
                if ((Integer) e.arg(0) == AUTO_ITEM) {
                    e.result(nextUnreserved("ItemRegistry", ITEMS) - 256);
                }
            });
        }
    }

    /** Whether the plan reserves this block number for a classic mod. */
    static boolean reservedBlock(int id) {
        return BLOCKS.contains(id);
    }

    /** The registry's next number that it holds no entry at and the plan does not reserve. */
    private static int nextUnreserved(String registry, Set<Integer> reserved) {
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            Object instance = Class.forName(API + registry, true, loader).getField("INSTANCE").get(null);
            Class<?> simple = Class.forName(API + "SimpleRegistry", true, loader);
            Field nextId = simple.getDeclaredField("nextId");
            nextId.setAccessible(true);
            Method held = Class.forName(API + "Registry", true, loader).getMethod("get", int.class);
            int id = nextId.getInt(instance);
            while (reserved.contains(id) || held.invoke(instance, id) != null) {
                id++;
            }
            return id;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("ids.reserved: StationAPI's " + registry + " " + error, error);
        }
    }

    /** {@code 1-3 7} to its numbers. */
    static Set<Integer> parse(String ranges) {
        Set<Integer> out = new TreeSet<>();
        for (String part : ranges.trim().split(" +")) {
            if (part.isEmpty()) {
                continue;
            }
            int dash = part.indexOf('-', 1);
            int from = Integer.parseInt(dash < 0 ? part : part.substring(0, dash));
            int to = dash < 0 ? from : Integer.parseInt(part.substring(dash + 1));
            for (int n = from; n <= to; n++) {
                out.add(n);
            }
        }
        return out;
    }
}
