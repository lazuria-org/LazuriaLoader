package lazuria.mods.bridge125.api.era.worlds;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import lazuria.core.Hooks;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * What 1.2.5 mods keep of worlds that were left (rule {@code worlds.left-forgotten}). IC2 keeps its waiting work, and EE2
 * its open tablets, in static maps by the world or the player itself, and takes neither out: a client held every world
 * it had been in, some 15 MB for each time a guest came back or changed dimension. The classes with such maps tell of
 * themselves ({@code translate/StaticMaps}); as a world is left, the keys that are it, or stand in it, go.
 */
public final class LeftWorlds {
    /** Asked with a world: true when a host still keeps it, though the game itself is in another. */
    private static final String KEPT = "hosting.keeps-world";
    private static final List<Class<?>> HOLDERS = new CopyOnWriteArrayList<>();

    private LeftWorlds() {
    }

    /** A mod class with a static map is initialized. */
    public static void holds(Class<?> mod) {
        HOLDERS.add(mod);
    }

    /** The game plays in that world now: every other is left, but those a host keeps for its guests. */
    public static void entered(Object now) {
        forgetWorlds(world -> world != now && !Boolean.TRUE.equals(Hooks.fire(KEPT, world).result()));
    }

    /** {@code hosting.world-left}: a host let that world go. */
    public static void left(Object gone) {
        forgetWorlds(world -> world == gone);
    }

    /** A guest left its host: it is never that player again, though its world stays. */
    public static void leftBy(Object player) {
        forget(key -> key == player);
    }

    private static void forgetWorlds(Predicate<World> left) {
        forget(key -> {
            World world = world(key);
            return world != null && left.test(world);
        });
    }

    private static void forget(Predicate<Object> gone) {
        for (Class<?> mod : HOLDERS) {
            for (Field field : mod.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) && Map.class.isAssignableFrom(field.getType())) {
                    empty(field, gone);
                }
            }
        }
    }

    /**
     * The map is filled anew with what stays: an entity's hash is its number, which its server gives it after a mod has
     * put it in the map, and Java 8 then takes it out no more.
     */
    @SuppressWarnings("unchecked")
    private static void empty(Field field, Predicate<Object> gone) {
        try {
            field.setAccessible(true);
            Map<Object, Object> map = (Map<Object, Object>) field.get(null);
            if (map == null || map.isEmpty() || map.keySet().stream().noneMatch(gone)) {
                return;
            }
            Map<Object, Object> stays = new java.util.IdentityHashMap<>();
            map.forEach((key, value) -> {
                if (!gone.test(key)) {
                    stays.put(key, value);
                }
            });
            map.clear();
            map.putAll(stays);
        } catch (IllegalAccessException | RuntimeException kept) { // a map that lets nothing go keeps it, as before
            return;
        }
    }

    private static World world(Object key) {
        return key instanceof World ? (World) key : key instanceof Entity ? ((Entity) key).world
                : key instanceof BlockEntity ? ((BlockEntity) key).world : null;
    }
}
