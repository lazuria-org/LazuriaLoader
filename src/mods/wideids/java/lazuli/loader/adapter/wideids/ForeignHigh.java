package lazuli.loader.adapter.wideids;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The high bytes a jar-mod keeps on the game's chunk when it widened the ids itself ({@link WideStorage#own}
 * false): a byte array of one byte per block beside the game's own, under a name only that jar-mod knows.
 * A chunk packet writes the game's arrays raw, with no block callbacks, and so does {@link #clear}: the
 * game's setter would run the new block's add callback while the chunk is still arriving, and a
 * callback that reads its neighbours fails on the ones not loaded yet.
 */
final class ForeignHigh {
    private static final Map<Class<?>, Field> FOUND = new ConcurrentHashMap<>();

    private ForeignHigh() {
    }

    /**
     * Zeroes the high byte at {@code index} of a chunk whose getter showed {@code id} there, where the
     * game's array {@code low} holds its low byte, and returns the byte it held; {@code -1} when no
     * array of the chunk holds that high byte (nothing is written). The array is the one field that
     * matches; a class's array, once one matched alone, is kept.
     */
    static int clear(Object chunk, byte[] low, int index, int id) {
        if ((low[index] & 0xFF) != (id & 0xFF)) {
            return -1;
        }
        int high = id >>> 8 & 0xFF;
        Field known = FOUND.get(chunk.getClass());
        byte[] array = known == null ? find(chunk, low, index, high) : read(known, chunk);
        if (array == null || array.length != WideStorage.VOLUME || (array[index] & 0xFF) != high) {
            return -1;
        }
        array[index] = 0;
        return high;
    }

    /** Puts back a byte {@link #clear} took from the wrong array (the getter still shows it), and forgets that array. */
    static void restore(Object chunk, int index, int high) {
        Field known = FOUND.remove(chunk.getClass());
        byte[] array = known == null ? null : read(known, chunk);
        if (array != null && high >= 0) {
            array[index] = (byte) high;
        }
    }

    private static byte[] find(Object chunk, byte[] low, int index, int high) {
        Field match = null;
        for (Class<?> type = chunk.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.getType() != byte[].class) {
                    continue;
                }
                field.setAccessible(true);
                byte[] value = read(field, chunk);
                if (value != null && value != low && value.length == WideStorage.VOLUME && (value[index] & 0xFF) == high) {
                    if (match != null) {
                        return null; // two arrays could be it: write neither
                    }
                    match = field;
                }
            }
        }
        if (match == null) {
            return null;
        }
        FOUND.put(chunk.getClass(), match);
        return read(match, chunk);
    }

    private static byte[] read(Field field, Object chunk) {
        try {
            return (byte[]) field.get(chunk);
        } catch (IllegalAccessException e) {
            return null;
        }
    }
}
