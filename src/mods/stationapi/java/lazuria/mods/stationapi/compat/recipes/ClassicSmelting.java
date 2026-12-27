package lazuria.mods.stationapi.compat.recipes;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Rule {@code recipes.classic-smelting} (docs/resolver/recipes.md, "Recipes"): the smelting table as a classic mod
 * reads it, with item ids for keys. StationAPI puts keys by stack and by tag in the game's table, and a classic
 * mod that walks it takes each key for a number: How Many Items' recipe screen stopped the game. Each classic
 * mod's read of the table gives this view of it: the recipes by id, and for an item that has only recipes by
 * stack, the first of them under its id. What is stored through the view goes to the table.
 */
public final class ClassicSmelting extends AbstractMap<Object, Object> {
    private final Map<Object, Object> table;

    private ClassicSmelting(Map<Object, Object> table) {
        this.table = table;
    }

    /** The view of the table a classic mod gets: it can keep it while StationAPI's mods still add recipes. */
    public static Map<Object, Object> smeltingById(Map<Object, Object> recipes) {
        return new ClassicSmelting(recipes);
    }

    /** A classic mod's class whose reads of the smelting table go through {@link #smeltingById}; null without one. */
    public static byte[] patch(byte[] bytes) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, 0);
        int sites = 0;
        for (MethodNode method : node.methods) {
            for (AbstractInsnNode insn : method.instructions.toArray()) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(RecipeSites.SMELTING)
                        && ((MethodInsnNode) insn).desc.equals("()Ljava/util/Map;")) {
                    method.instructions.insert(insn, new MethodInsnNode(Opcodes.INVOKESTATIC,
                            ClassicSmelting.class.getName().replace('.', '/'), "smeltingById",
                            "(Ljava/util/Map;)Ljava/util/Map;", false));
                    sites++;
                }
            }
        }
        if (sites == 0) {
            return null;
        }
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** The recipes by id now; StationAPI's by stack after them, where the item has none by id. */
    private Map<Object, Object> recipesById() {
        Map<Object, Object> out = new LinkedHashMap<>();
        table.forEach((key, value) -> {
            if (key instanceof Integer) {
                out.put(key, value);
            }
        });
        table.forEach((key, value) -> {
            if (SmeltingPlan.isStack(key)) {
                out.putIfAbsent(SmeltingPlan.describe(key)[0], value);
            }
        });
        return out;
    }

    @Override
    public Set<Entry<Object, Object>> entrySet() {
        return Collections.unmodifiableMap(recipesById()).entrySet();
    }

    @Override
    public Object get(Object key) {
        Object kept = table.get(key);
        return kept != null || !(key instanceof Integer) ? kept : recipesById().get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    @Override
    public Object put(Object key, Object value) {
        return table.put(key, value);
    }

    @Override
    public Object remove(Object key) {
        return table.remove(key);
    }
}
