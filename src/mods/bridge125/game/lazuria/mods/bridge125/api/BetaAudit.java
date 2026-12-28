package lazuria.mods.bridge125.api;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import lazuria.mods.bridge125.api.era.CodeSources;
import net.minecraft.crafting.recipe.Recipe;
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
        for (String name : BetaContent.MACHINES) {
            recipes(name);
        }
        for (String name : TOUCHED) {
            recipes(name);
        }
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

    /** The other tables {@link BetaContent} and {@link BetaIngredients} change. */
    private static final String[] TOUCHED = {
        "railcraft.common.util.crafting.RollingMachineCraftingManager", "thaumcraft.api.ThaumCraftApi", "ee.EEMaps",
        "ic2.api.CropCard",
    };

    /**
     * Every recipe of a table, a line each: the listings of a game with {@code bridge125.beta-only} on and of one with
     * it off show what keeping 1.2.5's own content out did to each.
     */
    private static void recipes(String name) {
        Class<?> type = BetaContent.type(name);
        for (Field field : type == null ? new Field[0] : type.getDeclaredFields()) {
            Object value = Modifier.isStatic(field.getModifiers()) ? BetaContent.read(type, field.getName(), null) : null;
            if (value == null || value.getClass() != type) {
                rows(name + "." + field.getName(), value);
                continue;
            }
            java.util.List<java.util.List<?>> columns = new java.util.ArrayList<>();
            for (Field held : type.getDeclaredFields()) {
                Object list = Modifier.isStatic(held.getModifiers()) ? null : BetaContent.read(type, held.getName(), value);
                rows(name + "." + held.getName(), list);
                if (list instanceof java.util.List) {
                    columns.add((java.util.List<?>) list);
                }
            }
            for (int i = 0; lazuria.core.TableRows.aligned(columns) && i < columns.get(0).size(); i++) {
                int row = i;
                System.out.println("[beta-recipe] " + name + " row: " + columns.stream().map(column -> text(column.get(row), 0))
                        .collect(java.util.stream.Collectors.joining(" | ")));
            }
        }
    }

    private static void rows(String where, Object table) {
        Collection<?> rows = table instanceof Map ? ((Map<?, ?>) table).entrySet() : table instanceof Collection
                ? (Collection<?>) table : table instanceof Object[] ? Arrays.asList((Object[]) table) : new java.util.ArrayList<>();
        for (Object row : rows) {
            System.out.println("[beta-recipe] " + where + ": " + text(row, 0));
        }
    }

    private static String text(Object o, int depth) {
        if (o == null || depth > 5) {
            return "-";
        } else if (o instanceof ItemStack) {
            ItemStack stack = (ItemStack) o;
            return (stack.getItem() == null ? "#" + stack.id : stack.getItem().getTranslationKey()) + ":" + stack.getMetadata()
                    + "x" + stack.size;
        } else if (o instanceof net.minecraft.item.Item) {
            return ((net.minecraft.item.Item) o).getTranslationKey();
        } else if (o instanceof net.minecraft.block.Block) {
            return ((net.minecraft.block.Block) o).getTranslationKey();
        } else if (o instanceof Map.Entry) {
            return text(((Map.Entry<?, ?>) o).getKey(), depth + 1) + "=" + text(((Map.Entry<?, ?>) o).getValue(), depth + 1);
        } else if (o instanceof Map) {
            return text(new java.util.ArrayList<>(((Map<?, ?>) o).entrySet()), depth);
        } else if (o instanceof Collection || o instanceof Object[]) {
            return (o instanceof Collection ? (Collection<?>) o : Arrays.asList((Object[]) o)).stream()
                    .map(one -> text(one, depth + 1)).collect(java.util.stream.Collectors.joining(" ", "[", "]"));
        } else if (o instanceof int[]) {
            return Arrays.toString((int[]) o);
        } else if (o instanceof Number || o instanceof String || o instanceof Boolean || o instanceof Character) {
            return o.toString();
        }
        StringBuilder all = new StringBuilder(o.getClass().getSimpleName()).append('(');
        boolean recipe = o instanceof Recipe; // the game's own and the bridge's too: most of the mods' are of those classes
        if (recipe) {
            all.append("output=").append(text(((Recipe) o).getResult(), depth + 1)).append(' ');
        }
        for (Class<?> type = o.getClass(); type != null && type != Object.class && (recipe || CodeSources.translated(type));
                type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    all.append(field.getName()).append('=').append(text(BetaContent.read(type, field.getName(), o), depth + 1))
                            .append(' ');
                }
            }
        }
        return all.append(')').toString();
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
