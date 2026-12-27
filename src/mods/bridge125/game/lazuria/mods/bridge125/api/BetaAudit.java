package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import lazuria.mods.bridge125.api.era.CodeSources;
import net.minecraft.item.ItemStack;

/** Lists what the mods' own tables still name of 1.2.5's blocks and items, once {@link BetaContent} is through. */
public final class BetaAudit {
    private BetaAudit() {
    }

    /**
     * {@code bridge125.beta-audit}: each static collection of the mods' classes that still names one of 1.2.5's own, to
     * the log, for a reader to tell what is asked for from what is given.
     */
    public static void audit(java.util.List<String> classes) {
        for (String name : classes) {
            try {
                Class<?> type = Class.forName(name.replace('/', '.'), true, BetaAudit.class.getClassLoader());
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                        field.setAccessible(true);
                        found(name + "." + field.getName(), field.get(null), 0);
                    }
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException unread) {
                System.out.println("[beta-audit] not read: " + name + ": " + unread);
            }
        }
    }

    private static void found(String where, Object o, int depth) {
        if (o == null || depth > 5) {
            return;
        } else if (o instanceof ItemStack) {
            if (BetaContent.era((ItemStack) o)) {
                System.out.println("[beta-audit] " + where + ": " + ((ItemStack) o).getTranslationKey() + ":"
                        + ((ItemStack) o).getMetadata());
            }
        } else if (o instanceof net.minecraft.item.Item || o instanceof net.minecraft.block.Block) {
            int id = o instanceof net.minecraft.block.Block ? ((net.minecraft.block.Block) o).id : ((net.minecraft.item.Item) o).id;
            if (BetaContent.owns(id)) {
                System.out.println("[beta-audit] " + where + ": number " + id);
            }
        } else if (o instanceof Map) {
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) o).entrySet()) {
                found(where + "<key>", entry.getKey(), depth + 1);
                found(where + "<value>", entry.getValue(), depth + 1);
            }
        } else if (o instanceof Collection || o instanceof Object[]) {
            for (Object one : o instanceof Collection ? (Collection<?>) o : Arrays.asList((Object[]) o)) {
                found(where, one, depth + 1);
            }
        } else if (CodeSources.translated(o.getClass())) {
            for (Class<?> type = o.getClass(); type != null && CodeSources.translated(type); type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers()) && !field.getType().isPrimitive()) {
                        found(where + ">" + type.getSimpleName() + "." + field.getName(), BetaContent.read(type, field.getName(), o), depth + 1);
                    }
                }
            }
        }
    }
}
