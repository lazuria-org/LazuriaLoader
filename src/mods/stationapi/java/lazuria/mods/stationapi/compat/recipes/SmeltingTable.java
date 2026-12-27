package lazuria.mods.stationapi.compat.recipes;

import java.util.HashMap;
import java.util.Map;

/**
 * The smelting manager's table with the plan in place (docs/resolver/recipes.md, "Recipes"): the game's recipes by
 * item id, and the recipes StationAPI's registry puts in the same table by stack or by tag. It keeps who stored each
 * key ({@link RecipeOwners}) and asks {@link SmeltingPlan#keepSmelting} before each store, so a reader of the
 * table (a recipe viewer, StationAPI's own lookup) finds what the plan keeps. It is a hash map like the game's, so
 * its keys come in the order they would without the plan.
 */
public final class SmeltingTable extends HashMap<Object, Object> {
    private static final long serialVersionUID = 1L;
    private final transient Map<Object, String> owners = new HashMap<>();
    /** StationAPI's keys by stack or tag, in the order first stored: the plan asks them in this order. */
    private final transient java.util.Set<Object> keys = new java.util.LinkedHashSet<>();

    SmeltingTable(Map<?, ?> recipes) {
        super();
        recipes.forEach((key, value) -> {
            super.put(key, value);
            owners.put(key, RecipeOwners.GAME);
        });
    }

    @Override
    public Object put(Object key, Object value) {
        return store(key, value, RecipeOwners.current());
    }

    /** Stores a recipe of {@code owner} when the plan keeps it. */
    public Object store(Object key, Object value, String owner) {
        if (!SmeltingPlan.keepSmelting(this, key, value, owner)) {
            return get(key);
        }
        owners.put(key, owner);
        if (!(key instanceof Integer)) {
            keys.add(key);
        }
        return super.put(key, value);
    }

    @Override
    public void putAll(Map<?, ?> recipes) {
        recipes.forEach(this::put);
    }

    @Override
    public Object putIfAbsent(Object key, Object value) {
        return containsKey(key) ? get(key) : put(key, value);
    }

    /** Who stored the key; {@code game} for a key it never saw stored. */
    String owner(Object key) {
        return owners.getOrDefault(key, RecipeOwners.GAME);
    }

    /** StationAPI's keys the table holds, by stack or tag, in the order first stored. */
    public synchronized java.util.List<Object> keys() {
        java.util.List<Object> out = new java.util.ArrayList<>();
        for (Object key : keys) {
            if (containsKey(key)) {
                out.add(key);
            }
        }
        return out;
    }

    /** Takes a key out on the plan's word: a recipe of a higher-ranked ecosystem's mod overrules it. */
    void overrule(Object key) {
        super.remove(key);
    }
}
