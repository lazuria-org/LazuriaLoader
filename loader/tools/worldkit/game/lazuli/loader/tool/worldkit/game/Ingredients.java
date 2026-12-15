package lazuli.loader.tool.worldkit.game;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * A recipe's ingredient cells when they are not plain stacks. StationAPI's recipes keep each cell as an
 * either-a-tag-or-a-stack value: the stack side reads as that stack, the tag side as the first item (lowest
 * number) whose registry entry is in the tag. Read through reflection, by method name: the kit does not
 * link against StationAPI. A value of any other kind reads as {@code null}, an empty cell; a tag no item is
 * found in reads as {@link #UNREAD}, so a reader never takes the cell for an empty one.
 */
final class Ingredients {
    private static final Map<Object, ItemStack> TAGS = new HashMap<>();
    private static final Map<Class<?>, Method> IS_IN = new HashMap<>();
    /** A tag cell whose items were not found. */
    static final ItemStack UNREAD = new ItemStack(0, 0, 0);

    private Ingredients() {
    }

    /** Whether a field value holds either-values: an object array or list whose first non-empty element is one. */
    static boolean holds(Object value) {
        Iterable<?> cells = value instanceof Object[] && !(value instanceof ItemStack[])
                ? java.util.Arrays.asList((Object[]) value) : value instanceof List ? (List<?>) value : null;
        if (cells == null) {
            return false;
        }
        for (Object cell : cells) {
            if (cell != null) {
                return either(cell);
            }
        }
        return false;
    }

    /** The cells of a value {@link #holds} accepted, as stacks ({@code null}: empty or unreadable). */
    static List<ItemStack> cells(Object value) {
        List<ItemStack> out = new ArrayList<>();
        Iterable<?> cells = value instanceof Object[] ? java.util.Arrays.asList((Object[]) value) : (List<?>) value;
        for (Object cell : cells) {
            out.add(cell == null ? null : stack(cell));
        }
        return out;
    }

    /**
     * Whether a field value holds Forge ore-dictionary cells (1.2.5's {@code ShapedOreRecipe} and
     * {@code ShapelessOreRecipe}): an object array or list of stacks and stack lists (at least one cell), a list
     * standing for any of its stacks.
     */
    static boolean ore(Object value) {
        Iterable<?> cells = value instanceof Object[] && !(value instanceof ItemStack[])
                ? java.util.Arrays.asList((Object[]) value) : value instanceof List ? (List<?>) value : null;
        boolean any = false;
        for (Object cell : cells == null ? java.util.Collections.emptyList() : cells) {
            if (cell != null && !(cell instanceof ItemStack) && !(cell instanceof List)) {
                return false;
            }
            any |= cell != null;
        }
        return any;
    }

    /** An ore-dictionary cell as a stack: the list's first stack ({@link #UNREAD} when it holds none). */
    static ItemStack oreCell(Object cell) {
        if (cell == null || cell instanceof ItemStack) {
            return (ItemStack) cell;
        }
        for (Object o : (List<?>) cell) {
            if (o instanceof ItemStack) {
                return (ItemStack) o;
            }
        }
        return UNREAD;
    }

    private static boolean either(Object cell) {
        try {
            cell.getClass().getMethod("left");
            cell.getClass().getMethod("right");
            return true;
        } catch (NoSuchMethodException error) {
            return false;
        }
    }

    private static ItemStack stack(Object cell) {
        try {
            Object right = side(cell, "right");
            if (right instanceof ItemStack) {
                return (ItemStack) right;
            }
            Object tag = side(cell, "left");
            return tag == null ? null : TAGS.computeIfAbsent(tag, Ingredients::first);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return UNREAD;
        }
    }

    private static Object side(Object cell, String name) throws ReflectiveOperationException {
        Method method = cell.getClass().getMethod(name);
        method.setAccessible(true); // the value's class is a private subclass of the public either type
        Object side = method.invoke(cell);
        return side instanceof Optional ? ((Optional<?>) side).orElse(null) : side;
    }

    private static Method isIn(Class<?> type, Object tag) {
        for (Method m : type.getMethods()) {
            if (m.getName().equals("isIn") && m.getParameterCount() == 1 && m.getParameterTypes()[0].isInstance(tag)) {
                return m;
            }
        }
        return null;
    }

    /** The lowest-numbered item whose registry entry is in the tag, or {@link #UNREAD}; an item without one is passed. */
    private static ItemStack first(Object tag) {
        for (Item item : Item.BY_ID) {
            if (item == null) {
                continue;
            }
            try {
                Object entry = item.getClass().getMethod("getRegistryEntry").invoke(item);
                Method isIn = IS_IN.computeIfAbsent(entry.getClass(), type -> isIn(type, tag));
                if (isIn != null && Boolean.TRUE.equals(isIn.invoke(entry, tag))) {
                    return new ItemStack(item.id, 1, 0);
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                // an item outside the registry (a mod's, by id): not in any tag
            }
        }
        return UNREAD;
    }
}
