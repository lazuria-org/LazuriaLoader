package lazuria.multiplayer;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import lazuria.multiplayer.rules.ChunkPacing;
import lazuria.multiplayer.rules.WatchedPackets;
import lazuria.tests.RunTests;

/** State kept by the game half of the host. No game, world or connection is started. */
public final class HostLifetimeTests {
    private static final String GAME = "lazuria.multiplayer.game.";

    private HostLifetimeTests() {
    }

    static URLClassLoader game() throws Exception {
        Path out = Paths.get(RunTests.inputs[7]);
        return new URLClassLoader(new URL[] {out.resolve("game/client-named.jar").toUri().toURL(),
                out.resolve("classes/host-game-named.jar").toUri().toURL()}, HostLifetimeTests.class.getClassLoader());
    }

    static Object bare(Class<?> type) throws Exception {
        Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return unsafe.getType().getMethod("allocateInstance", Class.class).invoke(unsafe.get(null), type);
    }

    static Field field(Class<?> type, String name) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static void testAClosedMenuStillHearsOfItsRefusal() {
        lazuria.multiplayer.rules.LateRefusal late = new lazuria.multiplayer.rules.LateRefusal();
        if (late.answerLost(5)) {
            throw new AssertionError("no click was refused");
        }
        late.clickRefused(100);
        if (!late.answerLost(140) || late.answerLost(140)) {
            throw new AssertionError("told once, while the answer may be under way");
        }
        late.clickRefused(100);
        if (late.answerLost(141)) {
            throw new AssertionError("the answer came long before");
        }
    }

    public static void testOnlyTheLastWatcherDropsAChunksHistory() {
        long a = (-17L & 0x3ffffff) << 38 | (-1L & 0x3ffffff) << 12 | 64;
        long b = 64;
        long chunk = ChunkPacing.key(-2, -1);
        for (boolean separate : new boolean[] {true, false}) {
            lazuria.multiplayer.rules.SentPlaces<String> sent = new lazuria.multiplayer.rules.SentPlaces<>(separate);
            sent.put(a, "first");
            sent.put(b, "second");
            check(sent.places(chunk).contains(a) && sent.places(chunk).size() == (separate ? 1 : 2), "negative column");
            sent.drop(chunk);
            check((sent.get(a) == null) == separate && "second".equals(sent.get(b)), "only this chunk, only with mods");
            sent.put(a, "again");
            sent.forget(a);
            check(sent.get(a) == null && sent.get(b) != null, "a machine was broken");
        }
    }

    public static void testCompareTheChannelAndBytesBeforePacking() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> type = game.loadClass(GAME + "wire.Payloads$Description");
            Method of = type.getMethod("of", type, String.class, byte[].class);
            byte[] buffer = {1, 2};
            Object first = of.invoke(null, null, "valve", buffer);
            check(first == of.invoke(null, first, "valve", buffer.clone()), "same contents, new buffer");
            check(first != of.invoke(null, first, "tank", buffer), "only the channel changed");
            buffer[1] = 3;
            check(first != of.invoke(null, first, "valve", buffer), "a reused buffer changed");
            Object packet = type.getMethod("packet").invoke(first);
            byte[] bytes = (byte[]) packet.getClass().getField("payload").get(packet);
            check(java.util.Arrays.equals(bytes, HostWire.payload("valve", new byte[] {1, 2})), "original wire bytes");
            check(packet.getClass().getField("shouldDelay").getBoolean(packet), "behind save data");
        }
    }

    public static void testOnlyATraceKeepsTheTrip() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> proof = game.loadClass(GAME + "proof.Proof");
            Method send = proof.getMethod("chunkSent", String.class, int.class, int.class, Map.class);
            Map<Long, Integer> counts = new HashMap<>();
            for (int i = 0; i < 1000; i++) {
                send.invoke(null, "guest", i, -i, counts);
            }
            check(counts.isEmpty(), "a normal trip leaves no history");
            java.io.StringWriter trace = new java.io.StringWriter();
            field(proof, "trace").set(null, trace);
            send.invoke(null, "guest", 1, -1, counts);
            send.invoke(null, "guest", 1, -1, counts);
            check(trace.toString().contains("K guest 1 -1 2 tick "), "a trace still counts the return");
        }
    }

    public static void testMovingBeforeAChunkArrivesKeepsTheQueueInOrder() {
        ChunkPacing view = new ChunkPacing(10);
        LinkedHashSet<Long> pending = new LinkedHashSet<>();
        for (ChunkPacing.Step s : view.join(-1, -1)) {
            pending.add(s.key);
        }
        long first = view.next(() -> 0);
        check(pending.remove(first) && view.filled(first), "first data");
        check(view.next(() -> 4) == null, "full queue");
        for (int x : new int[] {32, -48, 64, -1}) {
            for (ChunkPacing.Step s : view.move(x, -1)) {
                if (s.load) {
                    pending.add(s.key);
                } else {
                    pending.remove(s.key);
                }
                check(view.has(s.key) == s.load && !view.filled(s.key), "unload or fresh announcement");
            }
        }
        check(view.filled(first), "overlap keeps its data");
        for (long k : pending) {
            check(!view.filled(k) && view.next(() -> 0) == k && view.filled(k), "the next waiting cell");
        }
        check(view.waitingForData() == 0 && view.leave().size() == 441 && !view.has(first), "empty after travel");
    }

    public static void testASaveKeepsChunksLoadedWhileItRan() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> type = game.loadClass(GAME + "world.SaveOrder");
            Object order = type.getConstructor().newInstance();
            Method only = type.getDeclaredMethod("only", java.util.List.class, java.util.Collection.class);
            Method restored = type.getDeclaredMethod("restored", java.util.List.class);
            only.setAccessible(true);
            restored.setAccessible(true);
            java.util.List<Integer> chunks = new java.util.ArrayList<>(java.util.Arrays.asList(1, 2, 3));
            only.invoke(order, chunks, java.util.Arrays.asList(3, 4, 1));
            check(chunks.equals(java.util.Arrays.asList(3, 1)), "in order, without an unloaded chunk");
            chunks.add(5);
            restored.invoke(order, chunks);
            check(chunks.equals(java.util.Arrays.asList(1, 2, 3, 5)), "another chunk loaded during the save");
            lazuria.multiplayer.rules.SaveTurns<Integer> turns = new lazuria.multiplayer.rules.SaveTurns<>();
            only.invoke(order, chunks, java.util.Collections.singleton(2));
            turns.written(2);
            restored.invoke(order, chunks);
            turns.after(chunks);
            turns.written(4);
            turns.after(chunks);
            check(chunks.equals(java.util.Arrays.asList(1, 3, 5, 2)), "only the written chunk went to the back");
        }
    }

    @SuppressWarnings("unchecked")
    public static void testAReplayBelongsToOnePlayerLife() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> type = game.loadClass(GAME + "modcode.GuestReplay");
            Object old = type.getConstructor().newInstance();
            Object next = type.getConstructor().newInstance();
            Field states = field(type, "states");
            Object mod = new Object();
            ((Map<Object, Object[]>) states.get(old)).put(mod, new Object[] {old});
            field(type, "collided").setBoolean(old, true);
            check(((Map<?, ?>) states.get(next)).isEmpty(), "a respawn gets no previous mod fields");
            check(!field(type, "collided").getBoolean(next), "a collision cannot keep the last player");
        }
    }

    public static void testAnUnloadedMachineNeedNotMarkItselfRemoved() throws Exception {
        lazuria.core.WeakIdentities<String, Integer> states = new lazuria.core.WeakIdentities<>();
        String left = new String("same");
        String stays = new String("same");
        states.put(left, 1);
        states.put(stays, 2);
        Map<?, ?> entries = (Map<?, ?>) field(states.getClass(), "entries").get(states);
        for (Object key : entries.keySet()) {
            java.lang.ref.Reference<?> reference = (java.lang.ref.Reference<?>) key;
            if (reference.get() == left) {
                reference.clear();
                reference.enqueue();
            }
        }
        check(states.get(left) == null && entries.size() == 1, "collected without a removal notice");
        check(states.get(stays) == 2, "equal machines keep their own state");
        states.removeIf((key, value) -> key == stays);
        check(states.isEmpty(), "an explicit removal still works");
    }

    public static void testAReplacementDoesNotInheritAFailedSave() {
        java.util.List<String> log = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ModFaults faults = new lazuria.multiplayer.modcode.ModFaults(log::add);
        Object old = new java.util.ArrayList<>();
        Object replacement = new java.util.ArrayList<>();
        java.util.function.Supplier<Integer> fails = () -> { throw new IllegalStateException(); };
        faults.call(old, "save", 0, fails);
        faults.call(old, "save", 1, fails);
        check(faults.call(old, "save", 2, () -> 1) == null, "still waiting");
        check(faults.call(replacement, () -> { throw new AssertionError("built a log line"); }, 2, () -> 2) == 2,
                "another machine at the same coordinates works");
        check(log.size() == 1, "only the broken one was logged");
    }

    public static void testACrowdedFieldPhaseReachesTheLastMachine() {
        lazuria.multiplayer.rules.FieldTurns turns = new lazuria.multiplayer.rules.FieldTurns(1, 2);
        java.util.List<Integer> seen = new java.util.ArrayList<>();
        Object[] machines = {1, 2, 3, 4, 5, 6};
        for (int i = 0; i < 3; i++) {
            turns.visit(machines, 0, true, Integer.class, m -> m != 3, seen::add);
        }
        check(seen.equals(java.util.Arrays.asList(1, 2, 4, 5, 6, 1)), "ineligible machines cost no turn");
        seen.clear();
        turns.visit(new Object[0], 0, true, Integer.class, m -> true, seen::add);
        for (int i = 0; i < 2; i++) {
            turns.visit(machines, 0, false, Integer.class, m -> true, seen::add);
        }
        check(seen.equals(java.util.Arrays.asList(1, 2, 1, 2)), "original order without mods");
    }

    public static void testAClosedHostOwnsItsFaultLogs() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> host = game.loadClass(GAME + "server.Host");
            Class<?> acts = game.loadClass(GAME + "guest.ModActs");
            Object first = acts.getConstructor(host).newInstance(bare(host));
            Object second = acts.getConstructor(host).newInstance(bare(host));
            Field log = field(acts, "faults");
            check(log.get(first) != log.get(second), "each host reports the first failure");
            for (Class<?> type : new Class<?>[] {acts, game.loadClass(GAME + "modcode.ModTicks")}) {
                for (Field f : type.getDeclaredFields()) {
                    check(f.getType() != host || !java.lang.reflect.Modifier.isStatic(f.getModifiers()), "no last host");
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    public static void testTheTitleScreenDoesNotHoldAJoinedWorld() throws Exception {
        try (URLClassLoader game = game()) {
            Object player = new Object();
            Field handler = field(game.loadClass(GAME + "menus.HostScreens"), "toldOn");
            handler.set(null, player);
            Object watch = field(game.loadClass(GAME + "joined.GuestDeath"), "watch").get(null);
            ((lazuria.multiplayer.rules.OwnDeath) watch).died(player, 10, 0);
            Map<Object, Integer> lost = (Map<Object, Integer>) field(game.loadClass(GAME + "joined.LostEntities"),
                    "gone").get(null);
            lost.put(player, 1);
            Method leave = game.loadClass(GAME + "joined.OldSelves").getDeclaredMethod("disconnected");
            leave.setAccessible(true);
            leave.invoke(null);
            check(handler.get(null) == null && lost.isEmpty(), "the old connection and waiting entities went");
            check(!((lazuria.multiplayer.rules.OwnDeath) watch).died(player, 0, 1), "no previous player");
        }
    }

    public static void testOnlyWatchersShareOneWrite() {
        java.util.List<Integer> guests = java.util.Arrays.asList(1, 2, 3);
        StringBuilder sent = new StringBuilder();
        int[] built = {0};
        for (boolean share : new boolean[] {true, false}) {
            WatchedPackets.send(guests, g -> false, share, () -> ++built[0], (g, p) -> sent.append(g));
            WatchedPackets.send(guests, g -> g != 2, share, () -> ++built[0], (g, p) -> sent.append(g).append(p));
        }
        check(sent.toString().equals("11311233"), "only watchers in order, one write with mods and two without");
    }

    private static void check(boolean condition, String reason) {
        if (!condition) {
            throw new AssertionError(reason);
        }
    }

    @SuppressWarnings("unchecked")
    public static void testAClosedWorldLetsGoOfSquaresAndAnchors() throws Exception {
        try (URLClassLoader game = game()) {
            Class<?> world = game.loadClass("net.minecraft.world.World");
            Class<?> squares = game.loadClass(GAME + "world.ChunkResidency");
            Class<?> anchors = game.loadClass(GAME + "world.KeptChunks");
            Map<Object, Object> held = (Map<Object, Object>) field(squares, "HOLDERS").get(null);
            Map<Object, Object> left = (Map<Object, Object>) field(anchors, "LEFT").get(null);
            Object home = bare(world);
            Object away = bare(world);
            for (Object w : new Object[] {home, away}) {
                held.put(w, new HashMap<Long, Integer>());
                left.put(w, new LinkedHashSet<Long>());
            }
            Method close = squares.getMethod("forget", world);
            close.invoke(null, away);
            check(!held.containsKey(away) && !left.containsKey(away), "the dimension closed");
            check(held.containsKey(home) && left.containsKey(home), "the home world stayed");
            close.invoke(null, home);
            check(held.isEmpty() && left.isEmpty(), "the host stopped");
        }
    }
}
