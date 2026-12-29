package lazuria.launch.screen;

import java.util.ArrayList;
import java.util.List;

public final class ScreenLinesTests {
    private ScreenLinesTests() {
    }

    public static void testAPacksStartShowsWhatAnOwnerNeeds() {
        ScreenLines lines = new ScreenLines(false);
        check(all(lines, "Dec 29, 2026 2:08:46 PM ModLoader init", "INFO: Mod Loaded: \"mod_A 1\"", "Overriding 12",
                "[host] side split: mod_A's tick hook runs once", "java.net.ConnectException: Connection refused",
                "\tat java.base/sun.nio.ch.Net.connect0(Native Method)"), "");
        check(all(lines, "Mod Loaded: mod_A 1.0", "Mod Loaded: mod_B 2"), "PROGRESS Loading mods: 1, mod_A 1.0|"
                + "PROGRESS Loading mods: 2, mod_B 2");
        check(all(lines, "[host] opening world world", "[host] Preparing spawn area: 64%"),
                "INFO Preparing level \"world\"|PROGRESS Preparing spawn area");
        check(all(lines, "java.lang.NullPointerException: x is null", "\tat iz.f(ItemStack.java:113)",
                "\tat hmi.Config.writeConfig(Config.java:51)", "Failed to load mod from \"mod_C.class\""), "");
        check(all(lines, "[host] Done (35098566560ns)! For help, type \"help\" or \"?\""), "ERROR A mod did not load: mod_C.class|"
                + "WARNING 1 mod reported a problem while loading. The server runs; console.log has them.|"
                + "GOOD Done (35.1s)! For help, type \"help\" or \"?\"");
    }

    public static void testAFailureOfARunningServerIsToldOnce() {
        ScreenLines lines = new ScreenLines(false);
        lines.of("[host] Done (1ns)! For help, type \"help\" or \"?\"");
        String[] thrown = {"java.lang.ClassCastException: a cannot be cast to b", "\tat java.base/java.util.ArrayList.forEach(A.java:1)",
            "\tat fizz.Breaker.update(Breaker.java:9)", "\tat fd.q(fd.java:2019)"};
        check(all(lines, thrown), "WARNING A mod failed and goes on: ClassCastException, a cannot be cast to b, in"
                + " fizz.Breaker.update. Told once.");
        check(all(lines, thrown), "");
        check(all(lines, "Exception in thread \"Thread-7\" java.lang.NullPointerException: no answer",
                "\tat SPCCheckVersion.run(SPCCheckVersion.java:58)"), ""); // its site is gone
        check(all(lines, "Exception in thread \"main\" java.lang.IllegalStateException: no world", "\tat a.b.C.d(C.java:1)"),
                "ERROR IllegalStateException, no world, in a.b.C.d");
    }

    public static void testPlayersComeAndGoWithoutTheirAddress() {
        String in = "[host] Steve [/127.0.0.1:5000] logged in with entity id 9 at (1.0, 2.0, 3.0)";
        check(all(new ScreenLines(false), in, "[host] Steve lost connection: disconnect.quitting",
                "[host] Steve lost connection: disconnect.timeout"), "GOOD Steve joined the game|INFO Steve left the game|"
                + "INFO Steve left the game: no answer for 30 seconds");
        check(all(new ScreenLines(false), "[host] Steve lost connection: game failed: ClassCastException, in some.Mod.draw"),
                "INFO Steve's game failed: ClassCastException, in some.Mod.draw");
        check(all(new ScreenLines(false), "[host] Connected players: "), "INFO Nobody is online.");
        check(all(new ScreenLines(true), in), "INFO " + in.substring(7)); // a panel reads the official line
        check(all(new ScreenLines(true), "[host] Done (12ns)! For help"), "GOOD Done (12ns)! For help");
    }

    public static void testASlowServerSaysSoNowAndThen() {
        ScreenLines lines = new ScreenLines(false);
        String slow = "[host] stats tps=9.80 tick=101.0ms heap=1MB guests=2 dim0 entities=7 longest=900ms";
        check(all(lines, slow), ""); // still starting
        lines.of("[host] Done (1ns)!");
        check(all(lines, slow, slow, slow), "WARNING Can't keep up! 9 of 20 ticks a second.");
        check(all(lines, slow.replace("9.80", "20.00")), "");
    }

    private static String all(ScreenLines lines, String... given) {
        List<String> out = new ArrayList<>();
        for (String line : given) {
            for (ScreenLines.Shown shown : lines.of(line)) {
                out.add(shown.kind + " " + shown.text);
            }
        }
        return String.join("|", out);
    }

    private static void check(String got, String wanted) {
        if (!got.equals(wanted)) {
            throw new AssertionError("got:    " + got + "\nwanted: " + wanted);
        }
    }
}
