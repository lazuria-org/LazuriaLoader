package lazuria.mods.bridge125;

import java.util.Collections;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.sites.MobSites;
import lazuria.mods.bridge125.sites.RenderSites;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 1.2.5 entity models and mobs on the official Beta client: a mod model's 1.2.5
 * {@code render(entity, ...)} reached from Beta's {@code render}, with the entity Beta's render
 * dispatcher records ({@link RenderSites}).
 */
public final class Era125EntityTests {
    private static final String U = "net/minecraft/unmapped/";

    private Era125EntityTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void testAModModelDrawsWithTheEntityBeingDrawn() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "BeeModel", null, "ho", null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Lnn;FFFFFF)V", null, null);
        m.visitCode();
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitVarInsn(Opcodes.ALOAD, 1);
        for (int local = 2; local <= 7; local++) {
            m.visitVarInsn(Opcodes.FLOAD, local);
        }
        m.visitMethodInsn(Opcodes.INVOKESPECIAL, "ho", "a", "(Lnn;FFFFFF)V", false);
        m.visitVarInsn(Opcodes.ALOAD, 0);
        m.visitIntInsn(Opcodes.SIPUSH, 128);
        m.visitFieldInsn(Opcodes.PUTFIELD, "BeeModel", "l", "I");
        m.visitInsn(Opcodes.RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        MethodVisitor draw = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "draw", "(Lho;Lnn;)V", null, null);
        draw.visitCode();
        draw.visitVarInsn(Opcodes.ALOAD, 0);
        draw.visitVarInsn(Opcodes.ALOAD, 1);
        for (int arg = 0; arg < 6; arg++) {
            draw.visitInsn(Opcodes.FCONST_0);
        }
        draw.visitMethodInsn(Opcodes.INVOKEVIRTUAL, "ho", "a", "(Lnn;FFFFFF)V", false);
        draw.visitInsn(Opcodes.RETURN);
        draw.visitMaxs(0, 0);
        draw.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("BeeModel.class", w.toByteArray());
        ModTranslation.Result result = Bridge125Tests.translate("clientOfficial", classes);
        check(result.problems.isEmpty(), "a mod model's 1.2.5 render is reached: " + result.problems);
        String render = Bridge125Tests.mappings("clientOfficial").mapMethod("intermediary", U + "C_36076665",
                "m_61514729", "(FFFFFF)V");
        Set<String> beta = calls(result, "BeeModel", render, "(FFFFFF)V");
        check(beta.contains("EntityModels.entity"), "Beta's render passes the entity being drawn: " + beta);
        Set<String> own = calls(result, "BeeModel", null, null);
        check(own.containsAll(java.util.Arrays.asList("EntityModels.render", "EntityModels.renderSuper",
                "EntityModels.textureWidth")), "the model's calls and texture size go to EntityModels: " + own);
    }

    /** A mod monster's {@code isValidLightLevel()}, which 1.2.5's silverfish has too, is what Beta's spawn test asks. */
    public static void testAModMonstersOwnSpawnLightIsAsked() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "DayMob", null, "yy", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lxd;)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "yy", "<init>", "(Lxd;)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor light = w.visitMethod(Opcodes.ACC_PROTECTED, "aa", "()Z", null, null);
        light.visitCode();
        light.visitInsn(Opcodes.ICONST_1);
        light.visitInsn(Opcodes.IRETURN);
        light.visitMaxs(0, 0);
        light.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("DayMob.class", w.toByteArray());
        ModTranslation.Result result = Bridge125Tests.translate("clientOfficial", classes);
        check(result.problems.isEmpty(), "a mod monster's own spawn light is asked: " + result.problems);
        lazuria.mods.bridge125.sites.SpawnSites sites = new lazuria.mods.bridge125.sites.SpawnSites(
                Bridge125Tests.mappings("clientOfficial"));
        java.util.Map<String, byte[]> patched = new TreeMap<>();
        Set<String> asked = new TreeSet<>();
        for (String target : sites.targets()) {
            byte[] bytes = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            patched.put(target + ".class", bytes);
            for (MethodNode m : Bridge125Tests.fullNode(bytes).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("api/era/Mobs")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(new TreeSet<>(java.util.Arrays.asList("answersLight", "spawnLight"))),
                "Beta's spawn test asks the mob: " + asked);
        ClassLoader game = Bridge125Tests.client(patched);
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
        }
    }

    /** A mod mob's {@code getMaxHealth()} is its starting health and the most Beta's {@code heal} gives it. */
    public static void testAModMobStartsAndHealsToItsMostHealth() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "BigMob", null, "acq", null);
        MethodVisitor init = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "(Lxd;)V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitVarInsn(Opcodes.ALOAD, 1);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, "acq", "<init>", "(Lxd;)V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(0, 0);
        init.visitEnd();
        MethodVisitor most = w.visitMethod(Opcodes.ACC_PUBLIC, "d", "()I", null, null);
        most.visitCode();
        most.visitIntInsn(Opcodes.BIPUSH, 60);
        most.visitInsn(Opcodes.IRETURN);
        most.visitMaxs(0, 0);
        most.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("BigMob.class", w.toByteArray());
        ModTranslation.Result result = Bridge125Tests.translate("clientOfficial", classes);
        check(result.problems.isEmpty(), "a mod mob's getMaxHealth is asked: " + result.problems);
        Set<String> built = calls(result, "BigMob", "<init>", null);
        check(built.contains("Mobs.startHealth"), "the built mob starts with its most health: " + built);
        MobSites sites = new MobSites(Bridge125Tests.mappings("clientOfficial"));
        java.util.Map<String, byte[]> patched = new TreeMap<>();
        int asked = 0;
        for (String target : sites.targets()) {
            byte[] bytes = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            patched.put(target + ".class", bytes);
            for (MethodNode m : Bridge125Tests.fullNode(bytes).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    asked += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("maxHealth") ? 1 : 0;
                }
            }
        }
        check(asked == 2, "Beta's heal stops at the mob's most health: " + asked);
        patched.put("BigMob.class", result.entries.get("BigMob.class"));
        ClassLoader game = Bridge125Tests.client(patched);
        for (String target : sites.targets()) {
            Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
        }
        Class.forName("BigMob", true, game); // and the translated mob
    }

    /**
     * A mod entity's 1.2.5 {@code attackEntityFrom(source, amount)} gets Beta's {@code takeDamage(attacker, amount)},
     * which calls it with the attacker's source, and its {@code super} call goes on to Beta's damage.
     */
    public static void testAModEntitysDamageOverrideHearsBetasHits() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "HurtEntity", null, "nn", null);
        MethodVisitor hurt = w.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Lmd;I)Z", null, null);
        hurt.visitCode();
        hurt.visitVarInsn(Opcodes.ALOAD, 0);
        hurt.visitVarInsn(Opcodes.ALOAD, 1);
        hurt.visitVarInsn(Opcodes.ILOAD, 2);
        hurt.visitMethodInsn(Opcodes.INVOKESPECIAL, "nn", "a", "(Lmd;I)Z", false);
        hurt.visitInsn(Opcodes.IRETURN);
        hurt.visitMaxs(0, 0);
        hurt.visitEnd();
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("HurtEntity.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("HurtEntity"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        check(result.problems.isEmpty(), "a mod entity's 1.2.5 damage override is reached: " + result.problems);
        lazuria.api.Mappings names = Bridge125Tests.mappings("clientOfficial");
        String betaDesc = "(L" + U + "C_42232651;I)Z";
        String beta = names.mapMethod("intermediary", U + "C_42232651", "m_40469716", betaDesc);
        Set<String> added = calls(result, "HurtEntity", beta, names.mapDescriptor("intermediary", betaDesc));
        check(added.containsAll(java.util.Arrays.asList("Mobs.passing", "Mobs.source")),
                "Beta's takeDamage calls the override with the attacker's source: " + added);
        Set<String> own = calls(result, "HurtEntity", null, null);
        check(own.contains("Mobs.takeDamageSuper"), "the override's super call goes on to Beta's damage: " + own);
    }

    /** A mod mob's death code runs though Beta lets it die within damage its override passed on: each has a mark of its own. */
    public static void testAModMobsDeathInItsPassedDamageIsItsOwn() throws Exception {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Slime", null, "acq", null);
        MethodVisitor dies = w.visitMethod(Opcodes.ACC_PUBLIC, "a", "(Lmd;)V", null, null);
        dies.visitInsn(Opcodes.RETURN);
        dies.visitMaxs(0, 0);
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("Slime.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(), Collections.singletonList("Slime"),
                Bridge125Tests.tiny(), "clientOfficial", Bridge125Tests.mappings("clientOfficial"),
                Bridge125Tests.game("clientOfficial")::get, Bridge125Tests.api("clientOfficial")::get, Game125.of(StandIn125.jar()));
        lazuria.api.Mappings names = Bridge125Tests.mappings("clientOfficial");
        String desc = "(L" + U + "C_42232651;)V";
        Set<String> added = calls(result, "Slime", names.mapMethod("intermediary", U + "C_74425583", "m_21437816", desc),
                names.mapDescriptor("intermediary", desc));
        check(added.contains("Mobs.dying") && !added.contains("Mobs.passing"), "the death's own mark is asked: " + added);
    }

    public static void testBetaRecordsTheEntityItDraws() throws Exception {
        RenderSites sites = new RenderSites(Bridge125Tests.mappings("clientOfficial"));
        Set<String> asked = new TreeSet<>();
        java.util.Map<String, byte[]> classes = new TreeMap<>();
        for (String target : sites.targets()) {
            byte[] patched = sites.transform(target, Bridge125Tests.game("clientOfficial").get(target));
            classes.put(target + ".class", patched);
            for (MethodNode m : Bridge125Tests.fullNode(patched).methods) {
                for (AbstractInsnNode insn : m.instructions) {
                    if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.endsWith("/EntityModels")) {
                        asked.add(((MethodInsnNode) insn).name);
                    }
                }
            }
        }
        check(asked.equals(Collections.singleton("drawing")), "the dispatcher records the entity: " + asked);
        ClassLoader game = Bridge125Tests.client(classes);
        for (String target : sites.targets()) {
            try {
                Class.forName(target.replace('/', '.'), true, game); // the patched class verifies
            } catch (ExceptionInInitializerError windowless) {
                // verified and linked; its static state wants a window
            }
        }
    }

    /** The helper calls of {@code type}'s method {@code name desc}, or of each method when {@code name} is null. */
    static Set<String> calls(ModTranslation.Result result, String type, String name, String desc) {
        Set<String> out = new TreeSet<>();
        for (MethodNode m : Bridge125Tests.fullNode(result.entries.get(type + ".class")).methods) {
            if (name != null && !(m.name.equals(name) && (desc == null || m.desc.equals(desc)))) {
                continue;
            }
            for (AbstractInsnNode insn : m.instructions) {
                if (insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.contains("bridge125/api/")) {
                    MethodInsnNode call = (MethodInsnNode) insn;
                    out.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        return out;
    }
}
