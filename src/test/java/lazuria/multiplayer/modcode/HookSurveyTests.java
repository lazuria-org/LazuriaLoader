package lazuria.multiplayer.modcode;

/** What a mod's tick hook writes decides whether it runs for each guest ({@link HookSurvey}). */
public final class HookSurveyTests {
    private HookSurveyTests() {
    }

    /**
     * A patch that gave each player its own poison kept it in a class of ours. That counted as another mod's state, the
     * whole hook ran for no guest any more, and one that fell out of a floating world fell on to its death.
     */
    public static void testOurOwnNotesAreNoOtherModsState() {
        check(HookSurvey.framework("lazuria/mods/patches/aether/PoisonPatch$Effect"), "a patch's note for each player");
        check(HookSurvey.framework("lazuria/core/LoaderCore"), "what our own event counts, which a patch in the hook fires");
        check(HookSurvey.framework("PlayerAPI"), "a loader's own field");
        check(!HookSurvey.framework("MLHelper$VillageInfo"), "a village is a mod's own");
    }

    private static void check(boolean holds, String what) {
        if (!holds) {
            throw new AssertionError(what);
        }
    }
}
