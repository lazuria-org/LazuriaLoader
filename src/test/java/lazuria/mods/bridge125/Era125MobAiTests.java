package lazuria.mods.bridge125;

import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.sites.MobSites;
import lazuria.mods.bridge125.translate.MobAiMembers;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5's mob AI on the official Beta client: a mod mob's goal selectors, navigation and target members go to the
 * bridge ({@link MobAiMembers}), and Beta's mob tick asks the bridge for the AI tick ({@link MobSites}).
 */
public final class Era125MobAiTests {
    private Era125MobAiTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A mod mob that turns the AI on and fills its goal selector reaches the bridge's AI (the goal selectors and navigation are 1.2.5-only classes the fixture lacks), and is not refused. */
    public static void testAModMobsAiMembersGoToTheBridge() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "WispMob", null, "acq", null);
        MethodVisitor enabled = w.visitMethod(Opcodes.ACC_PUBLIC, "b_", "()Z", null, null);
        enabled.visitInsn(Opcodes.ICONST_1);
        enabled.visitInsn(Opcodes.IRETURN);
        enabled.visitMaxs(0, 0);
        MethodVisitor tick = w.visitMethod(Opcodes.ACC_PUBLIC, "g", "()V", null, null);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "WispMob", "aT", "()Lacq;", false);
        tick.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "WispMob", "c", "(Lacq;)V", false);
        tick.visitVarInsn(Opcodes.ALOAD, 0);
        tick.visitMethodInsn(Opcodes.INVOKESPECIAL, "acq", "g", "()V", false);
        tick.visitInsn(Opcodes.RETURN);
        tick.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = ModTranslation.translate(new TreeMap<>(Collections.singletonMap(
                "WispMob.class", w.toByteArray())), Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        Set<String> calls = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get("WispMob.class")).methods) {
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        check(calls.containsAll(new TreeSet<>(Arrays.asList("MobAi.mobAiTickSuper",
                "MobTargets.getAttackTarget", "MobTargets.setAttackTarget"))), "the mob AI members go to the bridge: " + calls);
    }

    /** A starter without goals lets this test exercise the same bridge entry as a mod mob's constructor. */
    public static void start(Object mob, Object world) {
    }

    public static void testAControlAndItsMobCanLeaveTogether() throws Exception {
        MobSites sites = new MobSites(Bridge125Tests.mappings("clientOfficial"));
        String name = sites.targets().iterator().next();
        TreeMap<String, byte[]> classes = new TreeMap<>();
        classes.put(name + ".class", sites.transform(name, Bridge125Tests.game("clientOfficial").get(name)));
        ClassWriter child = new ClassWriter(0);
        child.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC, "TestCreature", null, name, null);
        child.visitEnd();
        classes.put("TestCreature.class", child.toByteArray());
        ClassLoader game = Bridge125Tests.client(classes);
        Class<?> mob = game.loadClass(name.replace('/', '.'));
        Class<?> creature = game.loadClass("TestCreature");
        java.lang.reflect.Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        java.lang.reflect.Method bare = unsafe.getType().getMethod("allocateInstance", Class.class);
        Object a = bare.invoke(unsafe.get(null), creature);
        Object b = bare.invoke(unsafe.get(null), creature);
        Class<?> ai = game.loadClass("lazuria.mods.bridge125.api.era.MobAi");
        Class<?> targets = game.loadClass("lazuria.mods.bridge125.api.era.MobTargets");
        ai.getMethod("starters", java.util.Map.class).invoke(null,
                Collections.singletonMap(creature.getName(), Era125MobAiTests.class.getName()));
        ai.getMethod("start", mob).invoke(null, a);
        java.lang.reflect.Method enabled = ai.getMethod("aiEnabledSuper", mob);
        check((Boolean) enabled.invoke(null, a) && !(Boolean) enabled.invoke(null, b),
                "only the mob that ran the starter, even at equal network ids");
        mob.getField("aD").setInt(a, 17);
        check((Boolean) enabled.invoke(null, a), "the server's id did not turn off the mob's AI");
        Object control = new Object[] {a};
        ai.getMethod("movement", mob, Object.class).invoke(null, a, control);
        targets.getMethod("setAttackTarget", mob, mob).invoke(null, a, b);
        targets.getMethod("setAttackTarget", mob, mob).invoke(null, b, a);
        check(ai.getMethod("movement", mob).invoke(null, a) == control, "the live mob keeps its controls");
        java.lang.reflect.Field mind = mob.getField("lazuria$mind");
        check(java.lang.reflect.Modifier.isTransient(mind.getModifiers()) && mind.get(a) != mind.get(b), "per mob");
        mind.set(a, null);
        check(targets.getMethod("getAttackTarget", mob).invoke(null, a) == null, "no static copy remains");
        check(targets.getMethod("getAttackTarget", mob).invoke(null, b) == a, "the other mob's target stayed");
    }

    /** Beta's mob tick asks the bridge for its AI tick, once. */
    public static void testBetaMobTickAsksTheBridgeForTheAiTick() throws Exception {
        MobSites sites = new MobSites(Bridge125Tests.mappings("clientOfficial"));
        int asked = 0;
        for (String target : sites.targets()) {
            ClassNode node = Bridge125Tests.fullNode(sites.transform(target,
                    Bridge125Tests.game("clientOfficial").get(target)));
            for (MethodNode m : node.methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("api/era/MobAi")) {
                        asked++;
                    }
                }
            }
        }
        check(asked == 1, "Beta's mob tick asks the bridge's AI tick once: " + asked);
    }

    /**
     * A mod's own field hides none of the game's of another type: Thaumcraft's monolith keeps a number it calls {@code i}, as
     * its block entity's world is called in 1.2.5, and it never opened, for the world was not found under that name.
     */
    public static void testAModsOwnFieldHidesNoGameFieldOfAnotherType() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Cube", null, "kw", null);
        w.visitField(Opcodes.ACC_PRIVATE, "i", "I", null, null).visitEnd();
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "generate", "()V", null, null);
        for (String type : new String[] {"Lxd;", "I"}) {
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitFieldInsn(Opcodes.GETFIELD, "Cube", "i", type);
            m.visitInsn(Opcodes.POP);
        }
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        w.visitEnd();
        ModTranslation.Result result = ModTranslation.translate(new TreeMap<>(Collections.singletonMap(
                "Cube.class", w.toByteArray())), Collections.<String>emptyList(), Bridge125Tests.tiny(),
                "clientOfficial", Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get);
        check(result.problems.isEmpty(), "nothing refused: " + result.problems);
        ClassNode cube = Bridge125Tests.fullNode(result.entries.get("Cube.class"));
        java.util.List<String> read = new java.util.ArrayList<>();
        for (MethodNode method : cube.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof org.objectweb.asm.tree.FieldInsnNode) {
                    read.add(((org.objectweb.asm.tree.FieldInsnNode) insn).name + ((org.objectweb.asm.tree.FieldInsnNode) insn).desc);
                }
            }
        }
        ClassNode parent = Bridge125Tests.fullNode(Bridge125Tests.game("clientOfficial").get(cube.superName));
        check(read.size() == 2 && read.get(1).equals("iI") && parent.fields.stream().anyMatch(field ->
                (field.name + field.desc).equals(read.get(0))), "the block entity's own world, then the number: " + read);
    }

    /**
     * The methods of Beta a mod's override is called from are named with the class that has them: a mob's death was looked
     * for in every entity, kept a name nobody calls, and no mod mob's own death code ran (Thaumcraft's slime never burst).
     */
    public static void testAModsOverrideIsCalledFromAMethodBetaHas() throws Exception {
        for (Object[] table : new Object[][] {{"DamageOverrides", "ROWS", 3}, {"OverrideAdapters", "ADAPTED", 2}}) {
            java.lang.reflect.Field rows = Class.forName("lazuria.mods.bridge125.translate." + table[0]).getDeclaredField((String) table[1]);
            rows.setAccessible(true);
            int at = (Integer) table[2];
            lazuria.api.Mappings names = Bridge125Tests.mappings("clientOfficial");
            for (String[] row : (String[][]) rows.get(null)) {
                String method = names.mapMethod("intermediary", row[at], row[at + 1], row[at + 2])
                        + names.mapDescriptor("intermediary", row[at + 2]);
                ClassNode beta = Bridge125Tests.fullNode(Bridge125Tests.game("clientOfficial").get(names.mapClass("intermediary", row[at])));
                check(beta.methods.stream().anyMatch(own -> (own.name + own.desc).equals(method)), beta.name + " has no " + method
                        + " for " + row[0] + "." + row[1]);
            }
        }
    }
}
