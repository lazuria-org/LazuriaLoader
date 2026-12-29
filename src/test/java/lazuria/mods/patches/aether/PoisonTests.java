package lazuria.mods.patches.aether;

public final class PoisonTests {
    /** Every name stays as it is. */
    private static final lazuria.api.Mappings NAMES = (lazuria.api.Mappings) java.lang.reflect.Proxy.newProxyInstance(
            PoisonTests.class.getClassLoader(), new Class<?>[] {lazuria.api.Mappings.class},
            (proxy, method, a) -> a[method.getName().equals("mapField") ? 2 : 1]);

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

    /** A bucket of poison calls the mod's own method: with that one gone a guest's drink of it failed. */
    public static void testTheMethodABucketCallsStays() {
        org.objectweb.asm.tree.ClassNode poison = new org.objectweb.asm.tree.ClassNode();
        poison.name = "AetherPoison";
        org.objectweb.asm.tree.MethodNode afflict = new org.objectweb.asm.tree.MethodNode(PoisonPatch.ACC_PUBLIC
                | PoisonPatch.ACC_STATIC, "afflictPoison", "()Z", null, null);
        afflict.visitInsn(PoisonPatch.ICONST_1);
        afflict.visitFieldInsn(PoisonPatch.PUTSTATIC, "AetherPoison", "poisonTime", "I");
        afflict.visitInsn(PoisonPatch.ICONST_1);
        afflict.visitInsn(PoisonPatch.IRETURN);
        poison.methods.add(afflict);
        PoisonPatch.target(poison, NAMES);
        java.util.Set<String> kept = new java.util.TreeSet<>();
        poison.methods.forEach(m -> kept.add(m.desc));
        if (!kept.equals(new java.util.TreeSet<>(java.util.Arrays.asList("()Z", "(Lsn;)Z")))) {
            throw new AssertionError("the methods that poison: " + kept);
        }
    }
}
