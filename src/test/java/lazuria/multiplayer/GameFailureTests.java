package lazuria.multiplayer;

import lazuria.multiplayer.modcode.GameFailure;

/** What a joined client's failed game tells its host (rule {@code guest.failure-told}). */
public final class GameFailureTests {
    private GameFailureTests() {
    }

    public static void testAFailedGameNamesTheMod() {
        Throwable first = failure(new ClassCastException("a.Item is no b.Block"), "fd.a", "era125.railcraft.render.Balancer.renderItem",
                "mod_Other.tick");
        check(GameFailure.words(new RuntimeException("drawing", first), GameFailureTests::mod),
                "game failed: ClassCastException, in railcraft.render.Balancer.renderItem: a.Item is no b.Block");
        check(GameFailure.words(failure(new NullPointerException(), "fd.a"), GameFailureTests::mod), "game failed: NullPointerException");
        // the first cause has no method of a mod's, what it was wrapped in has
        check(GameFailure.words(failure(new RuntimeException(failure(new NullPointerException(), "fd.a")), "mod_Other.tick"),
                GameFailureTests::mod), "game failed: NullPointerException, in mod_Other.tick");
        String home = System.getProperty("user.home") + "/x";
        check(GameFailure.words(failure(new IllegalStateException(home), "fd.a"), GameFailureTests::mod),
                "game failed: IllegalStateException: ~/x");
    }

    public static void testAFailuresWordsAreShortAndPlain() {
        String page = new String(new char[60000]).replace('\0', 'x');
        String words = GameFailure.words(failure(new IllegalStateException("a\nb\u00a7c\u202e" + page), "fd.a"), GameFailureTests::mod);
        check(words.length() + "", "100"); // the longest the game reads
        check(words.substring(0, 46), "game failed: IllegalStateException: a?b?c?xxxx");
        // the same of what a stranger's client sends, whatever it wrote
        String told = GameFailure.told(GameFailure.MARK + "x\n[host] Steve lost connection\u001b[2J\u0000" + page);
        check(told.length() + " " + told.substring(0, 50), "100 game failed: x?[host] Steve lost connection?[2J?xx");
        check(GameFailure.told("Quitting"), null);
        check(GameFailure.told(null), null);
    }

    private static boolean mod(String name) {
        return name.startsWith("era125.") || name.startsWith("mod_");
    }

    private static <T extends Throwable> T failure(T error, String... frames) {
        StackTraceElement[] stack = new StackTraceElement[frames.length];
        for (int i = 0; i < frames.length; i++) {
            int dot = frames[i].lastIndexOf('.');
            stack[i] = new StackTraceElement(frames[i].substring(0, dot), frames[i].substring(dot + 1), "x", 1);
        }
        error.setStackTrace(stack);
        return error;
    }

    private static void check(String got, String wanted) {
        if (!java.util.Objects.equals(got, wanted)) {
            throw new AssertionError("got:    " + got + "\nwanted: " + wanted);
        }
    }
}
