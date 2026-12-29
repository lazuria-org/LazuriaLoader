package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.TreeMap;

public final class Era125PauseTests {
    private Era125PauseTests() {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void testThePauseMenuTicksWithoutTheWorld() throws Exception {
        ClassLoader game = Bridge125Tests.client(new TreeMap<>());
        String api = "lazuria.mods.bridge125.api.fml.common.";
        Class<?> fml = game.loadClass(api + "FMLCommonHandler");
        Class<?> handler = game.loadClass(api + "ITickHandler");
        Class<? extends Enum> kind = game.loadClass(api + "TickType").asSubclass(Enum.class);
        Object bus = fml.newInstance();
        List<String> calls = new ArrayList<>();
        Object listener = Proxy.newProxyInstance(game, new Class<?>[] {handler}, (p, m, a) -> {
            if (m.getName().equals("ticks")) {
                return EnumSet.allOf(kind);
            }
            calls.add(m.getName() + a[0]);
            return null;
        });
        fml.getMethod("registerTickHandler", handler).invoke(bus, listener);
        Method tick = fml.getMethod("gameTick", boolean.class, Object.class, Object.class, boolean.class);
        Object world = new Object();
        Object menu = new Object();
        for (boolean paused : new boolean[] {true, false}) {
            tick.invoke(bus, true, menu, world, paused);
            tick.invoke(bus, false, menu, world, paused);
        }
        if (!calls.equals(java.util.Arrays.asList("tickStart[WORLDGUI, GAME]", "tickEnd[WORLDGUI, GAME]",
                "tickStart[WORLD, WORLDGUI, GAME]", "tickEnd[WORLD, WORLDGUI, GAME]"))) {
            throw new AssertionError(calls);
        }
    }
}
