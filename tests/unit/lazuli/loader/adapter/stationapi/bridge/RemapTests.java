package lazuli.loader.adapter.stationapi.bridge;

import static lazuli.loader.adapter.stationapi.bridge.Fixtures.check;
import static lazuli.loader.adapter.stationapi.bridge.Fixtures.equal;
import static lazuli.loader.adapter.stationapi.bridge.Fixtures.refused;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The StationAPI bridge's remap from Babric names to Calamus gen2: the mapping join, string tokens
 * and class files (run against Calamus-named stubs).
 */
public final class RemapTests {
    private static final NameRemapper NAMES = new NameRemapper(Fixtures.mappings());
    static final String MOD = "package mod; public class Mod { public static String run() throws Exception {"
            + " net.minecraft.class_1 a = new net.minecraft.class_1(); a.field_1 = 7; a.method_1(a);"
            + " Class<?> c = Class.forName(\"net.minecraft.class_1\");"
            + " return c.getName() + \" \" + a.field_1 + \" \" + c.getField(\"field_1\").getName() + \" \" + a.method_5();"
            + " } private static Runnable lambda() { return () -> { }; } }";
    private RemapTests() {
    }

    public static void testClassesJoinOnEitherOfficialSide() {
        BridgeMappings mappings = Fixtures.mappings();
        equal("net/minecraft/unmapped/C_1", mappings.mapClass("net/minecraft/class_1"));
        equal("net/minecraft/unmapped/C_2", mappings.mapClass("net/minecraft/class_2"));
        equal("net/minecraft/unmapped/C_3", mappings.mapClass("net/minecraft/class_3"));
        equal("net/minecraft/unmapped/C_4", mappings.mapClass("net/minecraft/class_1$class_4"));
        equal("m_5", mappings.mapMember("method_6")); // two Babric names, one Calamus method
        equal("m_7", mappings.mapMember("method_7"));
        check(mappings.ownerBound("argo/Root"), "a library class that declares nothing is bound with its package");
        check(!mappings.ownerBound("net/minecraft/class_1"), "class_1 members are tokens");
    }

    public static void testJoinRefusesConflictsAndGaps() {
        String extraCalamus = Fixtures.CALAMUS + "c\tnet/minecraft/unmapped/C_8\th9\t\n";
        check(refused(() -> join(Fixtures.BABRIC, extraCalamus)).contains("join no Babric class"), "extra Calamus");
        String crossed = Fixtures.BABRIC.replace("c\tnet/minecraft/class_1\ta\tb", "c\tnet/minecraft/class_1\ta\td");
        check(refused(() -> join(crossed, Fixtures.CALAMUS)).contains("joins two Calamus classes"), "crossed sides");
        String twoTargets = Fixtures.BABRIC.replace("\tm\t()V\tmethod_2\tq\tmethod_2", "\tm\t()V\tmethod_1\tq\tmethod_2");
        check(refused(() -> join(twoTargets, Fixtures.CALAMUS)).contains("names 2 Calamus members"), "ambiguous");
        check(refused(() -> TinyFile.parse(Fixtures.HEADER + "\tescaped-names\n")).contains("escaped"), "escapes");
    }

    public static void testNameTokensInEachForm() {
        equal("net.minecraft.unmapped.C_1", NAMES.remap("net.minecraft.class_1"));
        equal("(ILnet/minecraft/unmapped/C_1;[Lnet/minecraft/unmapped/C_2;)Lnet/minecraft/unmapped/C_3;",
                NAMES.remap("(ILnet/minecraft/class_1;[Lnet/minecraft/class_2;)Lnet/minecraft/class_3;"));
        equal("Lnet/minecraft/unmapped/C_1;m_1(Lnet/minecraft/unmapped/C_1;)V",
                NAMES.remap("Lnet/minecraft/class_1;method_1(Lnet/minecraft/class_1;)V"));
        equal("net/minecraft/server/MinecraftServer.m_7", NAMES.remap("net/minecraft/server/MinecraftServer.method_7"));
        for (String kept : new String[] {"lambda$method_1$0", "stationapi_method_1", "method_1x", "class_1Mixin",
            "net/modificationstation/class_1", "mynet/minecraft/class_1", "net/minecraft/unmapped/C_1", "method_"}) {
            check(NAMES.remap(kept) == kept, "rewrote " + kept);
        }
        check(refused(() -> NAMES.remap("net/minecraft/class_99")).contains("unknown Babric class"), "class_99");
        NameRemapper names = new NameRemapper(Fixtures.mappings());
        equal("field_42 m_2", names.remap("field_42 method_2"));
        check(names.unknownMembers().contains("field_42"), "unknown member listed");
    }

    public static void testRemappedModLinksAgainstCalamusClasses() throws Exception {
        Path babric = Fixtures.compile(Fixtures.BABRIC_STUB, MOD);
        ClassFileRemapper.Result result = classes().remap(Files.readAllBytes(babric.resolve("mod/Mod.class")), "Mod");
        check(result.changed && !result.calamus, "the mod names Babric classes");
        Path bridged = Files.createTempDirectory("bridged");
        Files.createDirectories(bridged.resolve("mod"));
        Files.write(bridged.resolve("mod/Mod.class"), result.bytes);
        Path calamus = Fixtures.compile(Fixtures.CALAMUS_STUB);
        try (URLClassLoader loader = new URLClassLoader(new URL[] {bridged.toUri().toURL(), calamus.toUri().toURL()},
                null)) {
            equal("net.minecraft.unmapped.C_1 8 f_1 five", loader.loadClass("mod.Mod").getMethod("run").invoke(null));
        }
    }

    public static void testOwnerBoundAndMergedMembersAreRefused() throws Exception {
        Path sub = Fixtures.compile("package argo; public class Thing { public String parse() { return \"p\"; } }",
                "package mod; public class Sub extends argo.Thing { }");
        byte[] subclass = Files.readAllBytes(sub.resolve("mod/Sub.class"));
        check(refused(() -> classes().remap(subclass, "Sub")).contains("extends argo/Thing"), "subclass");
        Path twice = Fixtures.compile("package mod; public abstract class Twice { public abstract String method_5();"
                + " public abstract String method_6(); }");
        byte[] merged = Files.readAllBytes(twice.resolve("mod/Twice.class"));
        check(refused(() -> classes().remap(merged, "Twice")).contains("two methods become m_5"), "merge");
    }

    private static BridgeMappings join(String babric, String calamus) {
        return BridgeMappings.join(TinyFile.parse(babric), TinyFile.parse(calamus));
    }

    private static ClassFileRemapper classes() {
        return new ClassFileRemapper(new NameRemapper(Fixtures.mappings()));
    }

}
