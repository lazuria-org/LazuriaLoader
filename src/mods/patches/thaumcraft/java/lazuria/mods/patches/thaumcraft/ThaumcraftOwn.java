package lazuria.mods.patches.thaumcraft;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What an item of the mod remembers of the player that uses it, in a field of the item that all players share: when a
 * charm works next, which block the wand of equal trade gives. Two players with a charm of life each were healed by
 * turns, one at a time. Each number is the player's whose turn it is; {@link ThaumcraftCode} puts these in the fields'
 * place.
 */
public final class ThaumcraftOwn {
    private static final Map<Object, Map<String, Long>> NUMBERS = Collections.synchronizedMap(new WeakHashMap<>());

    private ThaumcraftOwn() {
    }

    public static long number(String name) {
        return of().getOrDefault(name, 0L);
    }

    public static void number(long value, String name) {
        of().put(name, value);
    }

    /** One tick of a hidden worker, as the player it works for. */
    public static void work(Object worker, Object player) {
        Thaumcraft.bridge("as", player, (Runnable) () -> Thaumcraft.call(worker.getClass(), "lazuria$work", worker));
    }

    /** The dimension of the world a block entity stands in. */
    public static int dimensionOf(Object blockEntity) {
        return (Integer) Thaumcraft.bridge("dimensionOf", blockEntity);
    }

    /** The world's own dimension, where the mod asks for that of the game's player. */
    public static byte dimension(Object world) {
        return ((Integer) Thaumcraft.bridge("dimension", world)).byteValue();
    }

    private static Map<String, Long> of() {
        Object turn = ThaumcraftSights.shown() == null ? ((Object[]) Thaumcraft.bridge("here"))[1] : ThaumcraftSights.shown();
        return NUMBERS.computeIfAbsent(turn, key -> new ConcurrentHashMap<>());
    }
}
