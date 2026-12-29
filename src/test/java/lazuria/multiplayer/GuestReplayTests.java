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

    public static void testAGuestKeyIgnoresTheOwnersScreen() throws Exception {
        try (URLClassLoader loader = gameTypes()) {
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Object h = bare(host);
            Object g = bare(guest);
            Object p = bare(player);
            Object mc = bare(loader.loadClass(GAME + "server.DedicatedHost"));
            field(host, "mc").set(h, mc);
            field(guest, "host").set(g, h);
            field(player, "guest").set(p, g);
            Field inventory = player.getField("inventory");
            inventory.set(p, bare(inventory.getType()));
            Field screen = mc.getClass().getField("screen");
            Object menu = bare(screen.getType());
            screen.set(mc, menu);
            Method message = loader.loadClass(GAME + "menus.GuestMenus").getMethod("message", player, Runnable.class);
            Object[] seen = {menu};
            RuntimeException failure = new IllegalStateException();
            try {
                message.invoke(null, p, (Runnable) () -> {
                    try {
                        seen[0] = screen.get(mc);
                    } catch (IllegalAccessException error) {
                        throw new AssertionError(error);
                    }
                    throw failure;
                });
            } catch (java.lang.reflect.InvocationTargetException error) {
                if (error.getCause() != failure) {
                    throw error;
                }
            }
            if (seen[0] != null || screen.get(mc) != menu) {
                throw new AssertionError("a guest key and the host shared a screen");
            }
        }
    }

    /** The Aether asks the game whether its player has been there: that is the guest, not who sits before the host. */
    public static void testAModFindsTheGuestsOwnStatistics() throws Exception {
        try (URLClassLoader loader = gameTypes()) {
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Class<?> achievement = loader.loadClass("net.minecraft.stat.achievement.AchievementStat");
            Object h = bare(host);
            Object mc = bare(loader.loadClass(GAME + "server.DedicatedHost"));
            field(host, "mc").set(h, mc);
            Path dir = java.nio.file.Files.createTempDirectory("guest-stats");
            Class<?> session = loader.loadClass("net.minecraft.client.Session");
            Class<?> kind = loader.loadClass("net.minecraft.stat.PlayerStats");
            Field stats = mc.getClass().getField("stats");
            Object owners = kind.getConstructor(session, java.io.File.class).newInstance(session.getConstructor(String.class,
                    String.class).newInstance("owner", ""), dir.toFile());
            stats.set(mc, owners);
            Object been = bare(achievement);
            field(loader.loadClass("net.minecraft.stat.Stat"), "id").set(been, 77);
            Object[] players = new Object[2];
            for (int i = 0; i < 2; i++) {
                Object g = bare(guest);
                field(guest, "host").set(g, h);
                field(guest, "closed").setBoolean(g, true); // its client hears nothing here
                field(guest, "stats").set(g, loader.loadClass(GAME + "guest.GuestStats").getConstructor(guest,
                        java.io.File.class).newInstance(g, dir.toFile()));
                players[i] = bare(player);
                field(player, "guest").set(players[i], g);
                field(guest, "player").set(g, players[i]);
            }
            Method as = host.getMethod("as", player, Runnable.class);
            Method has = kind.getMethod("hasAchievement", achievement);
            Method gain = kind.getMethod("increment", loader.loadClass("net.minecraft.stat.Stat"), int.class);
            Object boss = bare(achievement);
            field(loader.loadClass("net.minecraft.stat.Stat"), "id").set(boss, 78);
            field(achievement, "parent").set(boss, been);
            Object first = field(guest, "stats").get(field(player, "guest").get(players[0]));
            gain.invoke(first, boss, 1);
            if ((Boolean) has.invoke(first, boss)) {
                throw new AssertionError("an achievement before the one it builds on is not gained, as the client counts");
            }
            Object opened = bare(achievement);
            field(loader.loadClass("net.minecraft.stat.Stat"), "id").set(opened, 79);
            opened.getClass().getField("local").setBoolean(opened, true);
            Object wood = bare(achievement);
            field(loader.loadClass("net.minecraft.stat.Stat"), "id").set(wood, 80);
            field(achievement, "parent").set(wood, opened);
            gain.invoke(first, wood, 1);
            if (!(Boolean) has.invoke(first, wood)) {
                throw new AssertionError("an inventory a guest opens is its client's to count: the host hears of none");
            }
            int[] welcomes = {0, 0};
            if ((Boolean) has.invoke(field(guest, "stats").get(field(player, "guest").get(players[0])), (Object) null)) {
                throw new AssertionError("an achievement a mod never made is gained by nobody, as the game answers");
            }
            gain.invoke(owners, been, 1);
            for (int tick = 0; tick < 6; tick++) {
                int who = tick % 2;
                as.invoke(h, players[who], (Runnable) () -> {
                    try {
                        if (!(Boolean) has.invoke(stats.get(mc), been)) {
                            player.getMethod("incrementStat", loader.loadClass("net.minecraft.stat.Stat"), int.class)
                                    .invoke(players[who], been, 1);
                            welcomes[who]++;
                        }
                    } catch (ReflectiveOperationException error) {
                        throw new AssertionError(error);
                    }
                });
            }
            if (welcomes[0] != 1 || welcomes[1] != 1 || stats.get(mc) != owners) {
                throw new AssertionError("each guest is welcomed once, whatever the owner has reached: " + welcomes[0] + ", "
                        + welcomes[1]);
            }
        }
    }

    public static void testAChangeOfBodyOrWorldIsNotAJump() throws Exception {
        Path bridge = Paths.get(RunTests.inputs[7]).resolve("classes/bridge125-game-named.jar");
        try (URLClassLoader types = gameTypes();
                URLClassLoader loader = new URLClassLoader(new URL[] {bridge.toUri().toURL()}, types)) {
            Class<?> world = loader.loadClass("net.minecraft.world.World");
            Class<?> player = loader.loadClass("net.minecraft.entity.mob.player.PlayerEntity");
            Class<?> motion = loader.loadClass("lazuria.mods.bridge125.api.guests.GuestMotion");
            Class<?> keys = loader.loadClass("lazuria.mods.bridge125.api.guests.GuestKeys");
            Method lend = motion.getMethod("lend", player);
            Method back = motion.getMethod("takeBack", player);
            Object old = bare(loader.loadClass(GAME + "guest.GuestPlayer"));
            Object next = bare(old.getClass());
            player.getField("name").set(old, "rider");
            player.getField("name").set(next, "rider");
            Object here = bare(world);
            Object away = bare(world);
            Field data = field(world, "data");
            data.set(here, bare(data.getType()));
            data.set(away, bare(data.getType()));
            keys.getMethod("joined", player).invoke(null, old);
            try {
                for (int i = 0; i < 4; i++) {
                    Object p = i < 2 ? old : next;
                    Object w = i < 3 ? here : away;
                    data.getType().getMethod("setTime", long.class).invoke(data.get(w), (long) i);
                    player.getField("world").set(p, w);
                    player.getField("y").setDouble(p, 10 + i * 2);
                    Field speed = player.getField("velocityY");
                    lend.invoke(null, p);
                    double rise = speed.getDouble(p);
                    back.invoke(null, p);
                    if (speed.getDouble(p) != 0 || (i == 1 ? rise != 2 : rise >= 0)) {
                        throw new AssertionError("unexpected rise at step " + i + " of " + rise);
                    }
                }
            } finally {
                keys.getMethod("left", player).invoke(null, next);
            }
        }
    }

    public static void testAWorkerDoesNotWalkTheWorldForAPlayer() throws Exception {
        try (URLClassLoader loader = gameTypes()) {
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> realms = loader.loadClass(GAME + "server.Realms");
            Class<?> realm = loader.loadClass(GAME + "server.Realms$Realm");
            Class<?> world = loader.loadClass("net.minecraft.world.World");
            Object h = bare(host);
            Object worlds = bare(realms);
            Object home = bare(realm);
            Object w = bare(world);
            Object tile = bare(loader.loadClass("net.minecraft.block.entity.FurnaceBlockEntity"));
            Object p = bare(loader.loadClass(GAME + "guest.GuestPlayer"));
            Object own = bare(p.getClass());
            field(host, "gameThread").set(h, Thread.currentThread());
            field(host, "realms").set(h, worlds);
            field(realms, "home").set(worlds, home);
            field(realm, "world").set(home, w);
            field(world, "players").set(w, java.util.Collections.singletonList(p));
            tile.getClass().getField("world").set(tile, w);
            Method read = loader.loadClass(GAME + "modcode.NearestPlayer").getMethod("of", Object.class, Object.class);
            Field running = field(host, "running");
            Object before = running.get(null);
            running.set(null, h);
            try {
                java.util.concurrent.FutureTask<Object> work = new java.util.concurrent.FutureTask<>(
                        () -> read.invoke(null, own, tile));
                new Thread(work).start();
                if (work.get() != own || read.invoke(null, own, tile) != p) {
                    throw new AssertionError("only the game thread may select a nearby guest");
                }
            } finally {
                running.set(null, before);
            }
        }
    }

    public static void testNestedActionsKeepTheTravellersWorld() throws Exception {
        try (URLClassLoader loader = gameTypes()) {
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> world = loader.loadClass("net.minecraft.world.World");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Object h = bare(host);
            Object mc = bare(loader.loadClass(GAME + "server.DedicatedHost"));
            field(host, "mc").set(h, mc);
            Field current = mc.getClass().getField("world");
            Field in = player.getField("world");
            Object p = bare(player);
            // This body has left the connection. It can finish an action but must not send any chunks.
            field(player, "guest").set(p, bare(loader.loadClass(GAME + "guest.Guest")));
            Object home = bare(world);
            Object away = bare(world);
            in.set(p, home);
            Method as = host.getMethod("as", player, Runnable.class);
            RuntimeException failure = new IllegalStateException();
            Runnable move = () -> {
                try {
                    in.set(p, away);
                    current.set(mc, away);
                } catch (IllegalAccessException error) {
                    throw new AssertionError(error);
                }
                throw failure;
            };
            as.invoke(h, p, (Runnable) () -> {
                try {
                    as.invoke(h, p, move);
                    throw new AssertionError("the action lost its failure");
                } catch (ReflectiveOperationException error) {
                    if (error.getCause() != failure) {
                        throw new AssertionError(error);
                    }
                }
                try {
                    if (current.get(mc) != away) {
                        throw new AssertionError("the rest of the action runs in the old world");
                    }
                } catch (IllegalAccessException error) {
                    throw new AssertionError(error);
                }
            });
            if (current.get(mc) != null || field(host, "context").get(h) != null) {
                throw new AssertionError("the guest's world escaped the action");
            }
        }
    }

    private static final class Counter {
        int value = 4;
    }

    private static URLClassLoader gameTypes() throws Exception {
        Path deps = Paths.get(RunTests.inputs[4]).getParent();
        try (URLClassLoader jars = game()) {
            URL[] paths = java.util.Arrays.copyOf(jars.getURLs(), jars.getURLs().length + 1);
            paths[paths.length - 1] = deps.resolve("lwjgl-2.9.3.jar").toUri().toURL();
            return new URLClassLoader(paths, jars.getParent());
        }
    }

    @SuppressWarnings("unchecked")
    public static void testTheLivingUpdateKeepsATripAndReturnsBorrowedFields() throws Exception {
        try (URLClassLoader loader = gameTypes()) {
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
