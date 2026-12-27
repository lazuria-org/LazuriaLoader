package lazuria.tests;

import static lazuria.tests.RunTests.check;
import static lazuria.tests.RunTests.fails;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lazuria.core.events.Bus;
import lazuria.core.mapping.Hierarchy;
import lazuria.core.mapping.MappingModel;
import lazuria.core.mapping.Names;
import lazuria.core.pipeline.JarModSuper;
import lazuria.core.pipeline.MixinAbstracts;
import lazuria.core.pipeline.TransformTable;
import lazuria.core.registry.RegistryTable;
import lazuria.api.ClassTransform;
import lazuria.api.EventBus;
import lazuria.api.Registries;

/** The mapping model, the transform order, the event bus and the registry table. */
public final class CoreTests {
    private static final String TINY = "tiny\t2\t0\tintermediary\tofficial\tnamed\n"
            + "c\tC_1\ta\tBase\n\tm\t(LC_1;)V\tm_1\tb\tlink\n\tf\tI\tf_1\tc\tcount\n"
            + "c\tC_2\td\tChild\n";

    private CoreTests() {
    }

    private static MappingModel model() throws Exception {
        MappingModel model = new MappingModel("intermediary");
        model.read(new ByteArrayInputStream(TINY.getBytes(StandardCharsets.UTF_8)));
        return model;
    }

    public static void testInheritedMembersMapThroughTheDeclaringClass() throws Exception {
        MappingModel model = model();
        Hierarchy hierarchy = new Hierarchy(Collections.singletonList(
                name -> name.equals("d") ? new Hierarchy.Node("a", Collections.<String>emptyList())
                        : name.equals("Mod") ? new Hierarchy.Node("d", Collections.<String>emptyList()) : null));
        Names names = new Names(model, "official", "named", hierarchy);
        check(names.mapClass("d").equals("Child"), "class");
        check(names.mapMethod("Mod", "b", "(La;)V").equals("link"), "inherited method");
        check(names.mapField("Mod", "c", "I").equals("count"), "inherited field");
        check(names.mapMethod("Mod", "b", "(I)V").equals("b"), "other descriptor stays");
        check(names.mapDescriptor("(La;Ld;Ljava/lang/String;)V").equals("(LBase;LChild;Ljava/lang/String;)V"), "desc");
    }

    public static void testTransformsRunByPhaseThenPriority() {
        TransformTable table = new TransformTable();
        List<String> runs = new ArrayList<>();
        table.view("b", 20).register("patch", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> mark(runs, "patch", bytes));
        table.view("a", 10).register("late", ClassTransform.Phase.REPLACE, 5, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> mark(runs, "late", bytes));
        table.view("c", 30).register("early", ClassTransform.Phase.REPLACE, 1, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> mark(runs, "early", bytes));
        check(table.run("x", new byte[] {1}, true) != null, "changed");
        check(runs.equals(Arrays.asList("early", "late", "patch")), "order " + runs);
        check(table.run("y", new byte[] {1}, true) == null, "untargeted class unchanged");
    }

    /**
     * PlayerAPI's copy of the client's player adds the death that tells each player base; Good Death Messages'
     * override of the same method took its place and no classic mod heard of a death.
     */
    public static void testAMixinsOverrideCallsTheMethodAJarModAdded() throws Exception {
        byte[] parent = player("t/Living", "java/lang/Object", 1);
        byte[] copy = player("t/Player", "t/Living", 10);
        JarModSuper.noteAdded(player("t/Player", "t/Living", 0), copy);
        org.objectweb.asm.tree.ClassNode target = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(copy).accept(target, 0);
        JarModSuper.before(target);
        org.objectweb.asm.tree.ClassNode mixin = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(player("t/Player", "t/Living", 100)).accept(mixin, 0);
        org.objectweb.asm.tree.MethodNode override = mixin.methods.get(1);
        override.visitAnnotation("Lorg/spongepowered/asm/mixin/transformer/meta/MixinMerged;", true).visitEnd();
        target.methods.removeIf(m -> m.name.equals("die")); // Mixin takes the copy's method out and puts its own in
        target.methods.add(override);
        JarModSuper.after(target);
        org.objectweb.asm.ClassWriter out = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        target.accept(out);
        byte[] made = out.toByteArray();
        Class<?> type = new ClassLoader(CoreTests.class.getClassLoader()) {
            Class<?> load() {
                defineClass("t.Living", parent, 0, parent.length);
                return defineClass("t.Player", made, 0, made.length);
            }
        }.load();
        Object died = type.getMethod("die").invoke(type.getConstructor().newInstance());
        check(died.equals(111), "the mixin's, the jar-mod's and the game's death run, got " + died);
    }

    /**
     * Better Than Modern's mixin adds an abstract breeding food to the game's animal and writes it for the game's
     * animals; clicking Thaumcraft's trunk, an animal it does not know, ended the game.
     */
    public static void testAnAbstractMethodAMixinAddedAnswersNothing() throws Exception {
        org.objectweb.asm.tree.ClassNode animal = new org.objectweb.asm.tree.ClassNode();
        new org.objectweb.asm.ClassReader(player("t/Animal", "java/lang/Object", 0)).accept(animal, 0);
        int open = org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        animal.access |= org.objectweb.asm.Opcodes.ACC_ABSTRACT;
        animal.visitMethod(open, "speak", "()I", null, null).visitEnd();
        MixinAbstracts.before(animal);
        animal.visitMethod(open, "breedFood", "()Ljava/util/List;", null, null).visitEnd();
        animal.visitMethod(open, "weight", "(JI)D", null, null).visitEnd();
        MixinAbstracts.after(animal);
        org.objectweb.asm.ClassWriter out = new org.objectweb.asm.ClassWriter(0);
        animal.accept(out);
        byte[] made = out.toByteArray();
        byte[] trunk = player("t/Trunk", "t/Animal", 0);
        Class<?> type = new ClassLoader(CoreTests.class.getClassLoader()) {
            Class<?> load() {
                defineClass("t.Animal", made, 0, made.length);
                return defineClass("t.Trunk", trunk, 0, trunk.length);
            }
        }.load();
        Object it = type.getConstructor().newInstance();
        check(((java.util.List<?>) type.getMethod("breedFood").invoke(it)).isEmpty(), "no breeding food");
        check(type.getMethod("weight", long.class, int.class).invoke(it, 1L, 2).equals(0.0), "nothing as a number");
        check(java.lang.reflect.Modifier.isAbstract(type.getMethod("speak").getModifiers()),
                "the class's own abstract method stays");
    }

    /** A class whose {@code die()} adds {@code worth} to its parent's, or that declares none when it is worth 0. */
    private static byte[] player(String name, String parent, int worth) {
        org.objectweb.asm.ClassWriter w = new org.objectweb.asm.ClassWriter(org.objectweb.asm.ClassWriter.COMPUTE_MAXS);
        w.visit(org.objectweb.asm.Opcodes.V1_6, org.objectweb.asm.Opcodes.ACC_PUBLIC | org.objectweb.asm.Opcodes.ACC_SUPER,
                name, null, parent, null);
        org.objectweb.asm.MethodVisitor c = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        c.visitCode();
        c.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
        c.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
        c.visitInsn(org.objectweb.asm.Opcodes.RETURN);
        c.visitMaxs(0, 0);
        c.visitEnd();
        if (worth != 0) {
            org.objectweb.asm.MethodVisitor d = w.visitMethod(org.objectweb.asm.Opcodes.ACC_PUBLIC, "die", "()I", null, null);
            d.visitCode();
            d.visitLdcInsn(worth);
            if (!parent.equals("java/lang/Object")) {
                d.visitVarInsn(org.objectweb.asm.Opcodes.ALOAD, 0);
                d.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESPECIAL, parent, "die", "()I", false);
                d.visitInsn(org.objectweb.asm.Opcodes.IADD);
            }
            d.visitInsn(org.objectweb.asm.Opcodes.IRETURN);
            d.visitMaxs(0, 0);
            d.visitEnd();
        }
        w.visitEnd();
        return w.toByteArray();
    }

    /**
     * A host that replaces at definition runs the REPLACE phase alone, before other transformers,
     * and the rest over what they left: a transformer between the two keeps its change.
     */
    public static void testReplaceRunsAloneThenTheRestOverOtherTransformersWork() {
        TransformTable table = new TransformTable();
        List<String> runs = new ArrayList<>();
        table.view("a", 10).register("overlay", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> new byte[] {7});
        table.view("b", 20).register("patch", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> mark(runs, "patch", bytes));
        table.view("c", 30).register("define", ClassTransform.Phase.REPLACE, 0, ClassTransform.Scope.MOD,
                Collections.singleton("m"), (n, bytes) -> new byte[] {9});
        check(table.replaces("x", true) && !table.replaces("x", false), "game replace target");
        check(table.replaces("m", false) && !table.replaces("y", true), "mod replace target");
        byte[] replaced = table.replace("x", new byte[] {1}, true);
        check(replaced != null && replaced.length == 1 && replaced[0] == 7 && runs.isEmpty(), "replace alone");
        byte[] foreign = {7, 42};
        byte[] rest = table.afterReplace("x", foreign, true);
        check(rest != null && rest.length == 2 && rest[0] == 8 && rest[1] == 42 && runs.equals(Collections.singletonList("patch")),
                "the rest keeps the other transformer's change");
        check(table.afterReplace("m", new byte[] {1}, false) == null, "class path view skips the definition");
        check(table.replace("m", new byte[] {1}, false)[0] == 9, "definition replaces the mod class");
    }

    /** The report reads the changes while other threads still load classes: it gets a copy. */
    public static void testChangesAreReadAsACopy() {
        TransformTable table = new TransformTable();
        table.view("a", 1).register("p", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, bytes) -> mark(new ArrayList<>(), "p", bytes));
        table.run("x", new byte[] {1}, true);
        List<String> read = table.changes();
        table.run("x", new byte[] {1}, true);
        check(read.size() == 1 && table.changes().size() == 2, "copy " + read);
    }

    public static void testGameTransformsNeedTargetsAndTheSeal() {
        TransformTable table = new TransformTable();
        fails(() -> table.view("a", 1).register("t", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, null,
                (n, b) -> null), "transform.untargeted");
        table.view("a", 1).register("o", ClassTransform.Phase.OBSERVE, 0, ClassTransform.Scope.GAME, null,
                (n, b) -> b);
        fails(() -> table.run("x", new byte[] {1}, true), "transform.undeclared");
        TransformTable sealed = new TransformTable();
        sealed.seal();
        fails(() -> sealed.view("a", 1).register("t", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME,
                Collections.singleton("x"), (n, b) -> null), "transform.late");
    }

    public static void testListenersRunByPriorityThenRegistration() {
        Bus bus = new Bus();
        List<String> calls = new ArrayList<>();
        EventBus view = bus.view("t");
        view.on("e", 5, e -> calls.add("b"));
        view.on("e", 1, e -> calls.add("a"));
        view.on("e", 5, e -> calls.add("c"));
        bus.fire("e");
        check(calls.equals(Arrays.asList("a", "b", "c")), "order " + calls);
        view.on("boom", 0, e -> {
            throw new IllegalStateException("x");
        });
        fails(() -> bus.fire("boom"), "event.failed");
    }

    public static void testRegistryConflictsAndSnapshotOrder() {
        List<String> game = new ArrayList<>();
        RegistryTable table = new RegistryTable((kind, key, id, handle) -> game.add(kind + ":" + id));
        table.register(Registries.Kind.ENTITY, "m:a", "Walker", 110, Object.class);
        table.register(Registries.Kind.BLOCK, "m:a", "Block", 210, "b");
        fails(() -> table.register(Registries.Kind.ENTITY, "m:b", "Other", 110, Object.class), "registry.conflict");
        check(game.equals(Collections.singletonList("ENTITY:110")), "only entities reach the game " + game);
        check(table.snapshot().get(0).kind == Registries.Kind.BLOCK, "sorted by kind");
        check(table.firstFree(Registries.Kind.ENTITY, 110, 120) == 111, "first free");
        check(table.idOf(Registries.Kind.ENTITY, "Walker") == 110, "by key");
    }

    private static byte[] mark(List<String> runs, String name, byte[] bytes) {
        runs.add(name);
        byte[] next = bytes.clone();
        next[0]++;
        return next;
    }

    /** A derived archive's file has a name Windows takes: one with a {@code >} kept every 1.2.5 mod from loading there. */
    public static void testADerivedFileHasANameOnAnySystem() throws Exception {
        java.lang.reflect.Method name = Class.forName("lazuria.core.CoreContext").getDeclaredMethod("fileName", String.class);
        name.setAccessible(true);
        String[][] cases = {{"bridge-1.2.5-mod.zip@1.2.5>clientOfficial", "bridge-1.2.5-mod.zip@1.2.5_clientOfficial"},
            {"a:b|c?d*e\"f<g/h\\i", "a_b_c_d_e_f_g_h_i"}, {"![Beta 1.7.3] Pack 2.0.jar", "![Beta 1.7.3] Pack 2.0.jar"},
            {"ends. ", "ends"}};
        for (String[] c : cases) {
            if (!c[1].equals(name.invoke(null, c[0]))) {
                throw new AssertionError(c[0] + " is kept as " + name.invoke(null, c[0]) + ", not " + c[1]);
            }
        }
    }
}
