package lazuria.multiplayer;

import static lazuria.multiplayer.HostLifetimeTests.bare;
import static lazuria.multiplayer.HostLifetimeTests.field;
import static lazuria.multiplayer.HostLifetimeTests.game;

import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Collections;

/** The bodies and worlds here need no connection, client or chunk source. */
public final class HostTransitionTests {
    private static final String GAME = "lazuria.multiplayer.game.";

    private HostTransitionTests() {
    }

    public static void testAJavaFrameDoesNotMakeAGuestActionAModCall() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> split = loader.loadClass(GAME + "modcode.SideSplit");
            Class<?> api = lazuria.api.AdapterContext.class;
            Object names = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] {lazuria.api.Mappings.class},
                    (self, method, args) -> Collections.emptyList());
            Object context = java.lang.reflect.Proxy.newProxyInstance(loader, new Class<?>[] {api},
                    (self, method, args) -> names);
            Method mod = loader.loadClass(GAME + "guest.ModActs").getDeclaredMethod("mod", String.class);
            mod.setAccessible(true);
            Object before = field(split, "context").get(null);
            Method start = split.getMethod("start", api);
            start.invoke(null, context);
            try {
                if ((Boolean) mod.invoke(null, ArrayList.class.getName()) || (Boolean) mod.invoke(null, "java.lang.Math")) {
                    throw new AssertionError("a library error alone does not identify a mod");
                }
            } finally {
                start.invoke(null, before);
            }
        }
    }

    public static void testAFailedDelayedDigEndsAtThatGuest() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> settings = loader.loadClass(GAME + "server.HostSettings");
            Object g = bare(guest);
            Object h = bare(host);
            Object config = bare(settings);
            Class<?> log = lazuria.api.Diagnostics.class;
            StringBuilder lines = new StringBuilder();
            field(settings, "diagnostics").set(config, java.lang.reflect.Proxy.newProxyInstance(loader,
                    new Class<?>[] {log}, (proxy, method, args) -> lines.append(args[1])));
            field(settings, "mode").set(config, "lan");
            field(host, "settings").set(h, config);
            field(guest, "host").set(g, h);
            field(guest, "closed").setBoolean(g, true);
            // No player left to finish this dig. The same failure must not come back each tick.
            field(guest, "lateBreak").set(g, new int[] {1, 60, 1, 0, 1});
            Method tick = guest.getDeclaredMethod("tickDig");
            tick.setAccessible(true);
            tick.invoke(g);
            int first = lines.length();
            tick.invoke(g);
            if (first == 0 || lines.length() != first || field(guest, "lateBreak").get(g) != null) {
                throw new AssertionError("a failed dig was lost or tried again");
            }
        }
    }

    public static void testScreenKeepsItsBlockOnlyWhileOpen() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Class<?> block = loader.loadClass(GAME + "menus.MenuBlock");
            Class<?> use = loader.loadClass(GAME + "guest.Use");
            Object g = bare(guest);
            Object p = bare(player);
            Object origin = bare(block);
            field(block, "at").set(origin, new int[] {1, 0, 0, 0});
            field(player, "guest").set(p, g);
            field(guest, "screenBlock").set(g, origin);
            field(guest, "lastUse").set(g, field(use, "NONE").get(null));
            Method of = block.getDeclaredMethod("of", player);
            Method gone = block.getDeclaredMethod("screenGone", player);
            of.setAccessible(true);
            gone.setAccessible(true);
            if (of.invoke(null, p) != origin || (Boolean) gone.invoke(null, p)) {
                throw new AssertionError("a second screen lost its block");
            }
            player.getField("x").setDouble(p, 9);
            if (!(Boolean) gone.invoke(null, p)) {
                throw new AssertionError("a block without a machine still has a range");
            }
            for (String kind : new String[] {"ITEM", "ENTITY"}) {
                field(guest, "lastUse").set(g, new int[] {use.getField(kind).getInt(null), 3, 0, 0});
                if (of.invoke(null, p) != null) {
                    throw new AssertionError("an item or a moving cart inherited the last block");
                }
            }
            loader.loadClass(GAME + "menus.HostScreens").getMethod("closed", guest).invoke(null, g);
            if (field(guest, "screenBlock").get(g) != null) {
                throw new AssertionError("the closed screen kept its world");
            }
        }
    }

    public static void testASecondGuestSeesTheEndOfAShortChange() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> history = loader.loadClass(GAME + "world.SentEntities");
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> tile = loader.loadClass("net.minecraft.block.entity.BlockEntity");
            Object block = bare(loader.loadClass("net.minecraft.block.entity.FurnaceBlockEntity"));
            Object h = bare(host);
            lazuria.multiplayer.modcode.ModFaults faults = new lazuria.multiplayer.modcode.ModFaults(line -> { });
            field(host, "faults").set(h, faults);
            Class<?> changes = loader.loadClass(GAME + "world.WorldChanges");
            Object listener = changes.getConstructors()[0].newInstance(h, null, null);
            Object sent = field(changes, "sent").get(listener);
            Method full = history.getDeclaredMethod("entire", host, tile, long.class, byte[].class);
            Method change = history.getDeclaredMethod("changed", host, tile, long.class, byte[].class);
            full.setAccessible(true);
            change.setAccessible(true);
            byte[] idle = {1};
            // The first guest missed its save. The second gets a full chunk before the retry.
            full.invoke(sent, null, block, 1L, null);
            full.invoke(sent, null, block, 1L, idle);
            if (((java.util.List<?>) change.invoke(sent, null, block, 1L, idle)).size() != 1) {
                throw new AssertionError("one successful full send must not cancel another guest's retry");
            }
            full.invoke(sent, null, block, 0L, idle);
            full.invoke(sent, null, block, 0L, idle.clone());
            if (!((java.util.List<?>) change.invoke(sent, null, block, 0L, idle)).isEmpty()) {
                throw new AssertionError("an unchanged chunk needs no extra send");
            }
            for (byte[] save : new byte[][] {new byte[] {2}, null}) {
                if (save != null) {
                    full.invoke(sent, null, block, 0L, save);
                } else {
                    // The second guest gets the chunk on the same tick as a failed save.
                    faults.call(block, "save", 0, () -> { throw new IllegalStateException(); });
                    Method send = changes.getDeclaredMethod("sendBlockEntity", loader.loadClass(GAME + "guest.Guest"), tile);
                    send.setAccessible(true);
                    send.invoke(listener, bare(loader.loadClass(GAME + "guest.Guest")), block);
                    if (!((java.util.Set<?>) field(changes, "again").get(listener)).contains(block)) {
                        throw new AssertionError("a missed initial save needs another try");
                    }
                }
                for (int expected : new int[] {1, 0}) {
                    if (((java.util.List<?>) change.invoke(sent, null, block, 0L, idle)).size() != expected) {
                        throw new AssertionError("the second guest needs the idle state once");
                    }
                }
            }
        }
    }

    public static void testASecondGuestSeesTheSettledGauge() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> settings = loader.loadClass(GAME + "server.HostSettings");
            Class<?> mirror = loader.loadClass(GAME + "world.BlockEntityFields");
            Class<?> tile = loader.loadClass("net.minecraft.block.entity.BlockEntity");
            Object furnace = bare(loader.loadClass("net.minecraft.block.entity.FurnaceBlockEntity"));
            Object g = bare(guest);
            field(guest, "closed").setBoolean(g, true);
            Object config = bare(settings);
            field(settings, "mirrorSkip").set(config, "");
            Object book = mirror.getConstructors()[0].newInstance(config, null);
            Method of = loader.loadClass(GAME + "world.PlainFields").getDeclaredMethod("of", Class.class);
            of.setAccessible(true);
            java.lang.reflect.Field[] fields = (java.lang.reflect.Field[]) of.invoke(null, furnace.getClass());
            Method compare = mirror.getDeclaredMethod("compare", java.util.List.class, tile, fields.getClass());
            Method full = mirror.getDeclaredMethod("sendMoved", guest, tile);
            compare.setAccessible(true);
            full.setAccessible(true);
            int[] changed = (int[]) field(mirror, "changed").get(book);
            java.lang.reflect.Field gauge = fields[0];
            for (int reading : new int[] {12, 18}) {
                gauge.setInt(furnace, reading);
                compare.invoke(book, Collections.emptyList(), furnace, fields);
            }
            gauge.setInt(furnace, 21);
            full.invoke(book, g, furnace);
            gauge.setInt(furnace, 18);
            for (int expected : new int[] {0, -1}) {
                changed[0] = -1;
                compare.invoke(book, Collections.emptyList(), furnace, fields);
                if (changed[0] != expected) {
                    throw new AssertionError("correct the gauge after a short change once");
                }
            }
        }
    }

    public static void testLeavingEndsTheDig() throws Exception {
        try (URLClassLoader loader = game()) {
            Class<?> guest = loader.loadClass(GAME + "guest.Guest");
            Class<?> player = loader.loadClass(GAME + "guest.GuestPlayer");
            Class<?> host = loader.loadClass(GAME + "server.Host");
            Class<?> realms = loader.loadClass(GAME + "server.Realms");
            Class<?> world = loader.loadClass("net.minecraft.world.World");
            Object g = bare(guest);
            Object p = bare(player);
            Object h = bare(host);
            Object w = bare(world);
            Object worlds = bare(realms);
            field(host, "realms").set(h, worlds);
            field(realms, "home").set(worlds, bare(loader.loadClass(GAME + "server.Realms$Realm")));
            field(realms, "others").set(worlds, Collections.emptyMap());
            field(world, "entities").set(w, new ArrayList<>());
            field(world, "players").set(w, new ArrayList<>());
            field(player, "guest").set(p, g);
            field(guest, "lateBreak").set(g, new int[] {1, 60, 1, 0, 1});
            field(guest, "digY").setInt(g, 62);
            Method leave = loader.loadClass(GAME + "server.DimensionTravel").getDeclaredMethod("leave", host,
                    loader.loadClass("net.minecraft.entity.mob.player.PlayerEntity"), world);
            leave.setAccessible(true);
            leave.invoke(null, h, p, w);
            if (field(guest, "lateBreak").get(g) != null || field(guest, "digY").getInt(g) != -1) {
                throw new AssertionError("the old dig followed the player");
            }
        }
    }
}
