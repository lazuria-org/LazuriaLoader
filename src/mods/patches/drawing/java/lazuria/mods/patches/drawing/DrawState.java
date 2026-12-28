package lazuria.mods.patches.drawing;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import lazuria.api.Mappings;

/**
 * How the tesselator and a chunk's block renderer stand before a block is drawn, and put back after one that threw half
 * way: the corners it had laid down are forgotten, and a turned face or a forced picture is not the next block's. Each
 * number and switch of the two is kept, by whatever name a pack's own copy of them gives it.
 */
final class DrawState {
    private final String type;
    private final String instance;
    private final String count;
    private final String at;
    private Object tesselator;
    private Field[] tesselates;
    private Field[] draws;
    private Field corners;
    private Field index;

    /** The tesselator's class, the field of its one instance, its count of corners and its place in the buffer. */
    DrawState(String type, String instance, String count, String at) {
        this.type = type;
        this.instance = instance;
        this.count = count;
        this.at = at;
    }

    static DrawState of(Mappings names) {
        String type = "net/minecraft/unmapped/C_96603444";
        return new DrawState(names.mapClass("intermediary", type).replace('/', '.'),
                names.mapField("intermediary", type, "f_99414865", "L" + type + ";"),
                names.mapField("intermediary", type, "f_15150430", "I"),
                names.mapField("intermediary", type, "f_42570949", "I"));
    }

    private void find(Object renderer) throws ReflectiveOperationException {
        Class<?> own = Class.forName(type, true, renderer.getClass().getClassLoader());
        Field one = own.getDeclaredField(instance);
        one.setAccessible(true);
        corners = own.getDeclaredField(count);
        corners.setAccessible(true);
        index = own.getDeclaredField(at);
        index.setAccessible(true);
        tesselates = values(own, true);
        draws = values(renderer.getClass(), false);
        tesselator = one.get(null);
    }

    /** The fields of an object's own that hold a number or a switch: of the renderer not its hundred shades of light. */
    private static Field[] values(Class<?> of, boolean fractions) {
        List<Field> out = new ArrayList<>();
        for (Field field : of.getDeclaredFields()) {
            Class<?> kind = field.getType();
            if (!Modifier.isStatic(field.getModifiers()) && !Modifier.isFinal(field.getModifiers())
                    && (kind == int.class || kind == boolean.class || fractions && (kind == double.class || kind == float.class))) {
                field.setAccessible(true);
                out.add(field);
            }
        }
        return out.toArray(new Field[0]);
    }

    /** The state now; an empty one where this game's tesselator is not to be read. */
    Object now(Object renderer) {
        try {
            if (tesselates == null) {
                find(renderer);
            }
            Object[] out = new Object[tesselates.length + draws.length];
            for (int i = 0; i < tesselates.length; i++) {
                out[i] = tesselates[i].get(tesselator);
            }
            for (int i = 0; i < draws.length; i++) {
                out[tesselates.length + i] = draws[i].get(renderer);
            }
            return out;
        } catch (ReflectiveOperationException | RuntimeException unread) {
            return new Object[0];
        }
    }

    void restore(Object renderer, Object taken) {
        Object[] was = (Object[]) taken;
        if (was.length == 0) {
            return;
        }
        try {
            boolean drawn = false; // the block had the tesselator draw what it held, so nothing is left of what was before
            for (int i = 0; i < tesselates.length; i++) {
                drawn |= tesselates[i].equals(corners) && corners.getInt(tesselator) < (Integer) was[i];
            }
            for (int i = 0; i < tesselates.length; i++) {
                tesselates[i].set(tesselator, was[i]);
            }
            for (int i = 0; i < draws.length; i++) {
                draws[i].set(renderer, was[tesselates.length + i]);
            }
            if (drawn) {
                corners.setInt(tesselator, 0);
                index.setInt(tesselator, 0);
            }
        } catch (ReflectiveOperationException | RuntimeException unwritten) {
            // drawn on as it stands
        }
    }
}
