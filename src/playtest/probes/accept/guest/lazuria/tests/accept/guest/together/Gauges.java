package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import net.minecraft.block.entity.BlockEntity;

/**
 * The numbers a machine's screen draws its bars and gauges from: what the block entity, and the machine or engine it
 * holds, answer to the methods a screen asks ({@code getProgressScaled(int)}, {@code getEnergyStored()}). The same
 * methods asked on the host and on a guest that has the screen open tell a wrong bar.
 */
final class Gauges {
    /** Not whether IC2 has a machine in its power net ({@code isAddedToEnergyNet}): the net is the host's, no screen draws it. */
    private static final Pattern ASKED = Pattern.compile("^(?!isAddedTo)(get|is|has).*(Scaled|Progress|Stored|Energy|Heat|Burn|Cook"
            + "|Fuel|Level|Quantity|Amount|Vis|Taint|Working|Active)\\w*$");
    /** The scale a bar is asked in. */
    private static final int SCALE = 100;

    private Gauges() {
    }

    static Map<String, Double> of(BlockEntity entity) {
        Map<String, Double> out = new TreeMap<>();
        if (entity == null) {
            return out;
        }
        ask(out, "", entity);
        String mod = pack(entity.getClass());
        for (Class<?> type = entity.getClass(); type != BlockEntity.class && type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || !pack(field.getType()).equals(mod)) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object part = field.get(entity);
                    if (part != null && !(part instanceof BlockEntity) && !part.getClass().isEnum()) {
                        ask(out, field.getName() + ".", part);
                    }
                } catch (IllegalAccessException unread) {
                    out.put(field.getName() + ".unread", 1.0);
                }
            }
        }
        return out;
    }

    /** The first package of a class: a mod's own. */
    private static String pack(Class<?> type) {
        String name = type.getName();
        int dot = name.indexOf('.');
        return dot < 0 ? "" : name.substring(0, dot);
    }

    private static void ask(Map<String, Double> out, String prefix, Object of) {
        for (Method method : of.getClass().getMethods()) {
            Class<?>[] takes = method.getParameterTypes();
            boolean scaled = takes.length == 1 && takes[0] == int.class;
            if (takes.length > 1 || takes.length == 1 && !scaled || !ASKED.matcher(method.getName()).find()) {
                continue;
            }
            try {
                method.setAccessible(true);
                Object value = scaled ? method.invoke(of, SCALE) : method.invoke(of);
                if (value instanceof Number) {
                    out.put(prefix + method.getName(), ((Number) value).doubleValue());
                } else if (value instanceof Boolean) {
                    out.put(prefix + method.getName(), (Boolean) value ? 1.0 : 0.0);
                }
            } catch (ReflectiveOperationException | RuntimeException refused) {
                // a method that asks for more than a screen has: no gauge
            }
        }
    }
}
