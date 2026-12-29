package lazuria.mods.bridge125;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class Era125PowerPathTests {
    private Era125PowerPathTests() {
    }

    public static void testOnlyALiveRouteCanSpendPower() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Field field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        field.setAccessible(true);
        Method bare = field.getType().getMethod("allocateInstance", Class.class);
        Object world = bare.invoke(field.get(null), game.loadClass("fd"));
        Object chunk = bare.invoke(field.get(null), game.loadClass("lm"));
        Object sink = game.loadClass("js").getConstructor().newInstance();
        Object cable = game.loadClass("js").getConstructor().newInstance();
        Class<?> tile = game.loadClass("ow");
        tile.getField("d").set(sink, world);
        tile.getField("d").set(cable, world);
        tile.getField("e").setInt(cable, -1);
        Map<Object, Object> contents = new HashMap<>();
        chunk.getClass().getField("l").set(chunk, contents);
        Class<?> pos = beta.type("C_32594356");
        Object origin = pos.getConstructor(int.class, int.class, int.class).newInstance(0, 0, 0);
        contents.put(origin, sink);
        contents.put(pos.getConstructor(int.class, int.class, int.class).newInstance(15, 0, 0), cable);
        boolean[] loaded = {true};
        Object cache = Proxy.newProxyInstance(game, new Class<?>[] {game.loadClass("cl")}, (self, method, args) -> {
            boolean here = loaded[0] || (Integer) args[0] == 0;
            if (method.getReturnType() == boolean.class) {
                return here;
            }
            if (!here) {
                throw new AssertionError("loaded the cable chunk");
            }
            return chunk;
        });
        Field provider = world.getClass().getDeclaredField("v");
        provider.setAccessible(true);
        provider.set(world, cache);
        Method check = game.loadClass("lazuria.mods.bridge125.api.era.machines.PowerPaths")
                .getMethod("connected", Map.class, Object.class, tile, Set.class);
        Map<Object, Object> routes = new HashMap<>();
        routes.put(world, cable);
        Set<?> wires = Collections.singleton(cable);
        if (!(Boolean) check.invoke(null, routes, world, sink, wires) || routes.isEmpty()) {
            throw new AssertionError("a live cable across a border");
        }
        loaded[0] = false;
        if ((Boolean) check.invoke(null, routes, world, sink, wires) || !routes.isEmpty()) {
            throw new AssertionError("unloaded conductor");
        }
        loaded[0] = true;
        contents.put(origin, cable);
        routes.put(world, sink);
        if ((Boolean) check.invoke(null, routes, world, sink, null) || !routes.isEmpty()) {
            throw new AssertionError("a different sink at the same coordinates");
        }
    }
}
