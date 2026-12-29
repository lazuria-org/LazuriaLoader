package lazuria.multiplayer;

import lazuria.multiplayer.modcode.HostNamed;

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
}
