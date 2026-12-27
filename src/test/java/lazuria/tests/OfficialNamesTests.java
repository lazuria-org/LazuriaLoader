package lazuria.tests;

import static lazuria.tests.RunTests.check;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.zip.ZipFile;
import lazuria.core.archive.Jars;
import lazuria.core.hooks.SiteSet;
import lazuria.core.mapping.RuntimeMappings;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.BasicVerifier;

/** The official-name runtime mode: names stay official, and code built against them links. */
public final class OfficialNamesTests {
    private OfficialNamesTests() {
    }

    /** The client's mappings with the official names as the runtime namespace. */
    private static RuntimeMappings official() throws Exception {
        Map<String, byte[]> game = Jars.read(Paths.get(RunTests.inputs[3]));
        RuntimeMappings mappings = new RuntimeMappings("clientOfficial", "clientOfficial",
                name -> game.get(name + ".class"), Files.createTempDirectory("lazuria-official"));
        try (ZipFile calamus = new ZipFile(RunTests.inputs[4]);
                InputStream tiny = calamus.getInputStream(calamus.getEntry("mappings/mappings.tiny"))) {
            mappings.addTiny(tiny, "intermediary", "clientOfficial");
        }
        return mappings;
    }

    /** Under official names no name needs a redirect, but a Java later than 8 hides fields ModLoader looks for. */
    public static void testOfficialNamesAreRedirectedOnlyWhereJavaHidesFields() throws Exception {
        RuntimeMappings mappings = official();
        boolean java8 = System.getProperty("java.specification.version").startsWith("1.");
        check((mappings.reflectionNames("official") == null) == java8, "a redirect on Java 8, or none on a later one");
        String block = mappings.mapClass("intermediary", "net/minecraft/unmapped/C_81592558");
        check(!block.contains("/") && mappings.mapClass("official", block).equals(block),
                "official names map to themselves: " + block);
    }

    /**
     * A class generated at run time in official names, the way classic mods build proxies, passes
     * the jar-mod remap unchanged and links against the official game JAR: it reads the game's
     * static block table by its official name and finds stone at id 1.
     */
    public static void testARunTimeClassInOfficialNamesLinks() throws Exception {
        RuntimeMappings mappings = official();
        String block = mappings.mapClass("intermediary", "net/minecraft/unmapped/C_81592558");
        Path gameJar = Paths.get(RunTests.inputs[3]);
        FieldNode table = staticSelfArray(Jars.read(gameJar).get(block + ".class"), block);
        byte[] probe = mappings.remapClass("official", probe(block, table));
        try (URLClassLoader game = new URLClassLoader(new URL[] {gameJar.toUri().toURL()}, null)) {
            ClassLoader loader = new ClassLoader(game) {
                @Override
                protected Class<?> findClass(String name) throws ClassNotFoundException {
                    if (!name.equals("RuntimeProbe")) {
                        throw new ClassNotFoundException(name);
                    }
                    return defineClass(name, probe, 0, probe.length);
                }
            };
            Method blocks = loader.loadClass("RuntimeProbe").getMethod("blocks");
            Object[] list = (Object[]) blocks.invoke(null);
            check(list.length >= 256 && list[1] != null && list[1].getClass().getName().indexOf('.') < 0,
                    "the official block table links and holds stone");
        }
    }

    /** The generated hook patches, written in intermediary, apply to an official class and verify. */
    public static void testHookPatchesRoundTripThroughIntermediary() throws Exception {
        RuntimeMappings mappings = official();
        byte[] minecraft = Jars.read(Paths.get(RunTests.inputs[3])).get("net/minecraft/client/Minecraft.class");
        ClassNode node = new ClassNode();
        new ClassReader(mappings.toNamespace("intermediary", minecraft)).accept(node, 0);
        SiteSet sites = (SiteSet) Class.forName("lazuria.hooks.b173.SitePatches").newInstance();
        sites.apply("client.started", node);
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        ClassNode back = new ClassNode();
        new ClassReader(mappings.remapClass("intermediary", writer.toByteArray())).accept(back, 0);
        ClassNode original = new ClassNode();
        new ClassReader(minecraft).accept(original, 0);
        check(back.methods.size() == original.methods.size(), "same methods");
        int calls = 0;
        for (int i = 0; i < back.methods.size(); i++) {
            MethodNode method = back.methods.get(i);
            MethodNode before = original.methods.get(i);
            check(method.name.equals(before.name) && method.desc.equals(before.desc),
                    "official member names come back: " + method.name + method.desc);
            for (AbstractInsnNode insn = method.instructions.getFirst(); insn != null; insn = insn.getNext()) {
                calls += insn instanceof MethodInsnNode && ((MethodInsnNode) insn).name.equals("client_started") ? 1 : 0;
            }
            new Analyzer<BasicValue>(new BasicVerifier()).analyze(back.name, method);
        }
        check(calls > 0, "client.started was injected");
    }

    /**
     * Every class of the official client maps to intermediary and back with the same member names:
     * a member the mappings list without a client name (the world's biome source getter) keeps the
     * name of the interface method it implements.
     */
    public static void testEveryClientClassRoundTripsThroughIntermediary() throws Exception {
        RuntimeMappings mappings = official();
        int classes = 0;
        for (Map.Entry<String, byte[]> e : Jars.read(Paths.get(RunTests.inputs[3])).entrySet()) {
            if (!e.getKey().endsWith(".class")) {
                continue;
            }
            ClassNode original = new ClassNode();
            new ClassReader(e.getValue()).accept(original, ClassReader.SKIP_CODE);
            ClassNode back = new ClassNode();
            new ClassReader(mappings.remapClass("intermediary", mappings.toNamespace("intermediary", e.getValue())))
                    .accept(back, ClassReader.SKIP_CODE);
            for (int i = 0; i < original.methods.size(); i++) {
                MethodNode before = original.methods.get(i);
                MethodNode after = back.methods.get(i);
                check(after.name.equals(before.name) && after.desc.equals(before.desc), e.getKey() + ": "
                        + before.name + before.desc + " came back as " + after.name + after.desc);
            }
            classes++;
        }
        check(classes > 500, "the client's classes were read: " + classes);
    }

    private static FieldNode staticSelfArray(byte[] bytes, String owner) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE);
        for (FieldNode field : node.fields) {
            if ((field.access & Opcodes.ACC_STATIC) != 0 && field.desc.equals("[L" + owner + ";")) {
                return field;
            }
        }
        throw new AssertionError("no static block table in " + owner);
    }

    /** {@code public class RuntimeProbe { public static Object[] blocks() { return <block>.<table>; } }}. */
    private static byte[] probe(String block, FieldNode table) {
        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "RuntimeProbe", null, "java/lang/Object", null);
        MethodVisitor blocks = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "blocks",
                "()[Ljava/lang/Object;", null, null);
        blocks.visitCode();
        blocks.visitFieldInsn(Opcodes.GETSTATIC, block, table.name, table.desc);
        blocks.visitInsn(Opcodes.ARETURN);
        blocks.visitMaxs(0, 0);
        blocks.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
