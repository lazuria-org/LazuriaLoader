package lazuria.tests;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import lazuria.mods.patches.idresolver.IdResolverPatch;

/** ID Resolver's saved numbers for items whose mod asks from another start ({@code IdResolverPatch}). */
public final class IdResolverTests {
    private static final String COIN = "ItemID.ItemMoney|mod_MineColony|";

    private IdResolverTests() {
    }

    private static void check(String asked, String expected, Properties known, Map<String, Integer> starts) {
        String kept = IdResolverPatch.kept(asked, known, starts);
        if (expected == null ? kept != null : !expected.equals(kept)) {
            throw new AssertionError(asked + " is the file's " + expected + ", not " + kept);
        }
    }

    private static Properties coins() {
        Properties known = new Properties();
        for (int asked = 3375; asked <= 3377; asked++) {
            known.setProperty(COIN + asked, String.valueOf(asked + 28567));
        }
        known.setProperty("ItemID.ItemMoney|mod_Other|10", "1"); // another mod's of that name
        return known;
    }

    /** The counter stands seven lower: each coin is the file's coin of the same place, though a number falls on another. */
    public static void testAMovedClassKeepsItsNumbers() {
        Map<String, Integer> starts = new HashMap<>();
        Properties known = coins();
        for (int i = 0; i < 3; i++) {
            check(COIN + (3368 + i), COIN + (3375 + i), known, starts);
        }
        check(COIN + 3371, null, known, starts); // a fourth coin, which the file has none for
        starts.clear();
        for (int i = 0; i < 3; i++) { // one lower: 3375 is now the second coin's
            check(COIN + (3374 + i), COIN + (3375 + i), known, starts);
        }
    }

    /** A class the file knows as it is asked is left alone, and so is one it never saw. */
    public static void testAKnownClassIsLeftAlone() {
        Map<String, Integer> starts = new HashMap<>();
        check(COIN + 3375, COIN + 3375, coins(), starts);
        check(COIN + 3380, null, coins(), starts);
        check("ItemID.ItemNew|mod_New|3375", null, coins(), starts);
    }
}
