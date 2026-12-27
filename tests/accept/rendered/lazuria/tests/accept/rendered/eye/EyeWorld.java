package lazuria.tests.accept.rendered.eye;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** What this client holds of the world: its block entities, its chunks, the sections its renderer still has to draw. */
final class EyeWorld {
    private final EyeNames names;
    private final Object game;
    private final Object world;

    EyeWorld(EyeNames names, Object game) {
        this.names = names;
        this.game = game;
        this.world = names.get(game, "world");
    }

    /** The block entities at a place: class, then each number, flag and text field of it and its superclasses. */
    List<String> tile(int x, int y, int z) {
        List<String> out = new ArrayList<>();
        for (Object tile : new ArrayList<Object>((List<?>) names.get(world, "blockEntities"))) {
            if (names.number(tile, "x") == x && names.number(tile, "y") == y && names.number(tile, "z") == z) {
                out.add("tile " + tile.getClass().getName() + " " + fields(tile));
            }
        }
        if (out.isEmpty()) {
            out.add("tile none at " + x + " " + y + " " + z);
        }
        return out;
    }

    private static String fields(Object tile) {
        StringBuilder out = new StringBuilder();
        for (Class<?> c = tile.getClass(); c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !field.getType().isPrimitive() && field.getType() != String.class) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    out.append(field.getName()).append('=').append(field.get(tile)).append(' ');
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            }
        }
        return out.toString();
    }

    /**
     * The chunks within six of the player, a row per z: {@code .} not held, {@code 0} held without a block, else the
     * highest section that has one (base 36); then the renderer's sections there: drawn, drawn but not shown, waiting.
     */
    List<String> chunks() {
        Object player = names.get(game, "player");
        int px = (int) Math.floor(((Double) names.get(player, "x")) / 16);
        int pz = (int) Math.floor(((Double) names.get(player, "z")) / 16);
        char[][] map = new char[13][13];
        for (char[] row : map) {
            java.util.Arrays.fill(row, '.');
        }
        Object source = names.get(world, "chunkSource");
        Object held = names.get(source, "chunksByPos");
        for (Object chunk : held instanceof Map ? new ArrayList<Object>(((Map<?, ?>) held).values()) : java.util.Collections.emptyList()) {
            int x = names.number(chunk, "chunkX") - px + 6;
            int z = names.number(chunk, "chunkZ") - pz + 6;
            if (x >= 0 && x < 13 && z >= 0 && z < 13) {
                map[z][x] = top(chunk);
            }
        }
        List<String> out = new ArrayList<>();
        out.add("chunks about " + px + " " + pz + " of " + source.getClass().getName());
        for (char[] row : map) {
            out.add("  " + new String(row));
        }
        int[] counts = new int[4];
        Object renderer = names.get(game, "worldRenderer");
        Object sections = names.get(renderer, "chunks");
        for (Object section : sections instanceof Object[] ? (Object[]) sections : new Object[0]) {
            boolean dirty = Boolean.TRUE.equals(names.get(section, "dirty"));
            boolean[] empty = (boolean[]) names.get(section, "empty");
            counts[dirty ? 2 : empty[0] && empty[1] ? 1 : 0]++;
            counts[3] += Boolean.TRUE.equals(names.get(section, "occlusionVisible")) ? 0 : 1;
        }
        out.add("  sections drawn " + counts[0] + " empty " + counts[1] + " waiting " + counts[2] + " occluded " + counts[3]);
        return out;
    }

    private char top(Object chunk) {
        Object sections = names.get(chunk, "sections"); // StationAPI's flattened chunk
        if (sections instanceof Object[]) {
            Object[] all = (Object[]) sections;
            for (int i = all.length - 1; i >= 0; i--) {
                if (all[i] != null && !Boolean.TRUE.equals(call(all[i], "isEmpty"))) {
                    return Character.forDigit(Math.min(35, i + 1), 36);
                }
            }
            return '0';
        }
        byte[] blocks = (byte[]) names.get(chunk, "blocks");
        int top = 0;
        for (int i = 0; blocks != null && i < blocks.length; i++) {
            top = blocks[i] == 0 ? top : Math.max(top, (i & 127) / 16 + 1);
        }
        return Character.forDigit(top, 36);
    }

    private static Object call(Object on, String method) {
        try {
            return on.getClass().getMethod(method).invoke(on);
        } catch (ReflectiveOperationException error) {
            return null;
        }
    }
}
