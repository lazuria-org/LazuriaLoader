package lazuria.mods.patches.commands;

public final class KeptItemsTests {
    private KeptItemsTests() {
    }

    public static void testTwoDeathsBeforeEitherRespawn() {
        Object a = new Object();
        Object b = new Object();
        Object host = new Object();
        Object one = new Object();
        Object two = new Object();
        if (KeptItemsPatch.fresh(host, a) != null || KeptItemsPatch.put(one, a, host) != host
                || KeptItemsPatch.put(two, b, host) != host || KeptItemsPatch.saved(host, a) != one
                || KeptItemsPatch.saved(host, b) != two || KeptItemsPatch.saved(host, null) != host) {
            throw new AssertionError("death went to another player");
        }
        if (KeptItemsPatch.fresh(host, b) != null || KeptItemsPatch.saved(host, b) != null
                || KeptItemsPatch.saved(host, a) != one || KeptItemsPatch.fresh(host, null) != host) {
            throw new AssertionError("an old life supplied another inventory");
        }
    }
}
