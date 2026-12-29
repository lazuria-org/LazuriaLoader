package lazuria.multiplayer;

import lazuria.multiplayer.modcode.HostNamed;
import lazuria.multiplayer.rules.GuestLines;
import lazuria.multiplayer.rules.PlainText;
import lazuria.multiplayer.rules.ToldPlace;

/** What a client that joins takes from a host that does not tell the truth, without a game. */
public final class HostWordTests {
    private HostWordTests() {
    }

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    /** Whether the classes below were started: what a class does as it starts is what a host could have run. */
    static final java.util.Set<String> STARTED = new java.util.HashSet<>();

    static class Creature {
    }

    static final class Horse extends Creature {
        static {
            STARTED.add("Horse");
        }
    }

    static final class Installer {
        static {
            STARTED.add("Installer");
        }
    }

    abstract static class Beast extends Creature {
    }

    public static void testAHostNamesNoClassButAModsOfThatKind() {
        ClassLoader here = HostWordTests.class.getClassLoader();
        String in = HostWordTests.class.getName() + "$";
        check(HostNamed.kind(in + "Horse", Creature.class, type -> true, here) == Horse.class, "a mod's creature");
        check(HostNamed.kind(in + "Horse", Creature.class, type -> false, here) == null, "one that is no mod's");
        for (String name : new String[] {in + "Installer", in + "Beast", "java.lang.Runtime", "no.such.Thing", "", "[I", "../x"}) {
            check(HostNamed.kind(name, Creature.class, type -> true, here) == null, "a host's word for " + name);
        }
        check(STARTED.isEmpty(), "none of them was started to find out: " + STARTED);
    }

    /** A small frame that holds a great deal, and save data that names more than it holds, end as a broken stream does. */
    public static void testAHostsMessageHoldsSoMuchAndNoMore() throws Exception {
        java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
        try (java.util.zip.DeflaterOutputStream out = new java.util.zip.DeflaterOutputStream(raw)) {
            byte[] nothing = new byte[1 << 20];
            for (int i = 0; i < 40; i++) {
                out.write(nothing);
            }
        }
        check(raw.size() < 100_000, "forty megabytes in " + raw.size());
        long read = 0;
        try (java.io.DataInputStream in = lazuria.core.net.SideFrame.inflate(raw.toByteArray())) {
            byte[] some = new byte[8192];
            for (int n = in.read(some); n >= 0; n = in.read(some)) {
                read += n;
            }
            check(false, "all of it came out");
        } catch (java.io.IOException ends) {
            check(read <= lazuria.core.net.SideFrame.INFLATED, "and stops at " + read);
        }
    }

    public static void testAnEntityIsToldNowherePastTheWorld() {
        check(ToldPlace.there(-3.0e7, 300.5, 12.0) && ToldPlace.there(0.0, -64.0, 0.0), "a place in the world");
        for (double far : new double[] {1.0e300, -1.0e9, Double.NaN, Double.POSITIVE_INFINITY}) {
            check(!ToldPlace.there(far, 64.0, 0.0) && !ToldPlace.there(0.0, far, 0.0) && !ToldPlace.there(0.0, 64.0, far),
                    "a place at " + far);
            check(ToldPlace.motion(far) == 0.0, "a motion of " + far);
        }
        check(ToldPlace.motion(-3.9) == -3.9, "an arrow's motion");
    }

    public static void testAHostWritesNoPageIntoAPlayersLog() {
        GuestLines lines = new GuestLines();
        int written = 0;
        for (int i = 0; i < 1000; i++) {
            written += lines.next("the host", "host menu", 5) == null ? 0 : 1;
        }
        check(written == 20, "lines of one tick: " + written);
        String page = new String(new char[65000]).replace('\0', 'x') + "\n[host] a line of its own";
        String shown = PlainText.logged("a\nb" + page);
        check(shown.length() == 203 && shown.startsWith("a?b"), "one line, cut short: " + shown.length());
    }

    public static void testWhatIsTypedInAScreenOfOnesOwnStaysHere() {
        java.util.Set<String> causes = java.util.Collections.singleton("game.Uses");
        StackTraceElement[] key = {new StackTraceElement("mod.Map", "key", "Map.java", 1), new StackTraceElement("game.Game", "tick", "Game.java", 1)};
        StackTraceElement[] use = {new StackTraceElement("mod.Timer", "use", "Timer.java", 1),
            new StackTraceElement("game.Uses", "block", "Uses.java", 1)};
        lazuria.multiplayer.rules.SharedScreen shared = new lazuria.multiplayer.rules.SharedScreen();
        Object timer = new Object();
        Object map = new Object();
        Object page = new Object();
        check(!shared.has(null) && !shared.has(timer), "none yet");
        shared.opens(timer, false, use, causes);
        check(shared.has(timer) && !shared.has(map), "a machine's, by its use");
        shared.opens(page, true, key, causes);
        check(shared.has(page) && !shared.has(timer), "its next page, by its button");
        shared.opens(map, false, key, causes);
        check(!shared.has(map) && !shared.has(page), "a map's, by a key of the player's");
    }

    /** A mod's reader that throws loses its message; what this client itself cannot read is another matter. */
    public static void testAFaultyModLosesNoHost() {
        java.util.List<String> log = new java.util.ArrayList<>();
        lazuria.multiplayer.modcode.ActFaults faults = new lazuria.multiplayer.modcode.ActFaults(log::add,
                name -> name.startsWith("mod."), lazuria.multiplayer.modcode.ActFaults.HEARD);
        IllegalStateException reader = new IllegalStateException("no such place");
        reader.setStackTrace(new StackTraceElement[] {new StackTraceElement("mod.Reader", "read", "Reader.java", 1),
            new StackTraceElement("loader.Payloads", "fromHost", "Payloads.java", 1),
            new StackTraceElement("loader.Packet", "handle", "Packet.java", 1), new StackTraceElement("mod.Loop", "run", "Loop.java", 1)});
        check(faults.left("the host", "loader.Packet", reader) && faults.left("the host", "loader.Packet", reader), "a mod's");
        check(log.size() == 1 && log.get(0).startsWith("mod.Reader failed at what the host told"), "told once: " + log);
        java.io.IOException own = new java.io.IOException("a frame of 3000000 bytes");
        own.setStackTrace(new StackTraceElement[] {new StackTraceElement("loader.Wire", "read", "Wire.java", 1),
            new StackTraceElement("loader.Packet", "handle", "Packet.java", 1), new StackTraceElement("mod.Loop", "run", "Loop.java", 1)});
        check(!faults.left("the host", "loader.Packet", own), "the message itself, though a mod's code runs further out");
    }
}
