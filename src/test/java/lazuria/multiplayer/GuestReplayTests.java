package lazuria.multiplayer;

import static lazuria.multiplayer.HostLifetimeTests.bare;
import static lazuria.multiplayer.HostLifetimeTests.field;
import static lazuria.multiplayer.HostLifetimeTests.game;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Map;
import lazuria.tests.RunTests;

/** A player update in an empty world, without a game loop or connection. */
public final class GuestReplayTests {
    private static final String GAME = "lazuria.multiplayer.game.";

    private GuestReplayTests() {
    }

    private static final class Counter {
        int value = 4;
    }

    @SuppressWarnings("unchecked")
    public static void testTheLivingUpdateKeepsATripAndReturnsBorrowedFields() throws Exception {
        Path deps = Paths.get(RunTests.inputs[4]).getParent();
        try (URLClassLoader jars = game();
                URLClassLoader types = new URLClassLoader(new URL[] {deps.resolve("lwjgl-2.9.3.jar").toUri().toURL()},
                        jars.getParent());
                URLClassLoader loader = new URLClassLoader(jars.getURLs(), types)) {
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> settings = loader.loadClass(GAME + "server.HostSettings");
            Class<?> world = loader.loadClass("net.minecraft.world.World");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Class<?> replay = loader.loadClass(GAME + "modcode.GuestReplay");
            Object h = bare(host);
            Object config = bare(settings);
            field(settings, "mode").set(config, "dedicated");
            field(settings, "sideSplitReplay").setBoolean(config, true);
            field(host, "settings").set(h, config);
            field(host, "mc").set(h, bare(loader.loadClass(GAME + "server.DedicatedHost")));
            Object home = bare(world);
            Object away = bare(world);
            field(world, "entitiesInArea").set(home, new ArrayList<>());
            Class<?> chunks = field(world, "chunkSource").getType();
            field(world, "chunkSource").set(home, java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] {chunks},
                    (proxy, method, args) -> false));
            Object p = bare(player);
            field(player, "guest").set(p, bare(loader.loadClass(GAME + "guest.Guest")));
            player.getField("world").set(p, home);
            Field shape = player.getField("shape");
            shape.setAccessible(true);
            shape.set(p, bare(shape.getType()));
            Field inventory = player.getField("inventory");
            Object bag = bare(inventory.getType());
            inventory.set(p, bag);
            for (String name : new String[] {"items", "armor"}) {
                Field slots = bag.getClass().getField(name);
                slots.set(bag, java.lang.reflect.Array.newInstance(slots.getType().getComponentType(), 0));
            }

            Object state = replay.getConstructor().newInstance();
            field(player, "replay").set(p, state);
            field(replay, "random").set(state, new java.util.Random(0));
            Counter mod = new Counter();
            ((Map<Object, Object[]>) field(replay, "states").get(state)).put(mod, new Object[] {9});
            Method living = replay.getMethod("living", host, player, Runnable.class, Runnable.class);
            Runnable move = () -> {
                if (mod.value != 9) {
                    throw new AssertionError("the guest did not borrow its counter");
                }
                try {
                    player.getField("world").set(p, away);
                    player.getField("x").setDouble(p, 48);
                    player.getField("portalCooldown").setInt(p, 10);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            };
            living.invoke(null, h, p, move, (Runnable) () -> { });
            if (player.getField("x").getDouble(p) != 48 || player.getField("portalCooldown").getInt(p) != 10) {
                throw new AssertionError("the old place followed the guest to another world");
            }

            player.getField("world").set(p, home);
            RuntimeException failure = new IllegalStateException();
            try {
                living.invoke(null, h, p, (Runnable) () -> { }, (Runnable) () -> { throw failure; });
                throw new AssertionError("the collision's failure was lost");
            } catch (java.lang.reflect.InvocationTargetException error) {
                if (error.getCause() != failure || mod.value != 4) {
                    throw new AssertionError("the host did not get its counter back", error);
                }
            }
        }
    }
}
