package lazuria.mods.patches.aether;

public final class PoisonTests {
    private PoisonTests() {
    }

    public static void testPoisonAndCureFollowTheTargetBetweenTicks() {
        Object target = new Object();
        Object other = new Object();
        Object world = new Object();
        PoisonPatch.effect(target).poisonTime = 500;
        PoisonPatch.effect(target).world(world);
        PoisonPatch.effect(other).poisonTime = -500;
        if (PoisonPatch.effect(target).world() != world || PoisonPatch.effect(other).world() != null
                || PoisonPatch.effect(target).poisonTime != 500 || PoisonPatch.effect(other).poisonTime != -500) {
            throw new AssertionError("the antidote or dimension crossed players");
        }
    }
}
