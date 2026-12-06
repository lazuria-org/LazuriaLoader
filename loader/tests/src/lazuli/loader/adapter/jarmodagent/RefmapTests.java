package lazuli.loader.adapter.jarmodagent;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.TreeMap;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.spi.Archive;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

/** JarModAgent transform archives: claiming them, and refmaps rewriting transformer annotations. */
public final class RefmapTests {
    private RefmapTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** A transformer with {@code @CInject(method = {"runTick"}, target = @CTarget(value = "INVOKE", target = "..."))}. */
    private static byte[] transformer(String name) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, name, null, "java/lang/Object", null);
        MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC, "hook", "()V", null, null);
        AnnotationVisitor inject = method.visitAnnotation("Lnet/lenni0451/classtransform/annotations/injection/CInject;",
                false);
        AnnotationVisitor methods = inject.visitArray("method");
        methods.visit(null, "runTick");
        methods.visitEnd();
        AnnotationVisitor target = inject.visitAnnotation("target", "Lnet/lenni0451/classtransform/annotations/CTarget;");
        target.visit("value", "INVOKE");
        target.visit("target", "Lnet/minecraft/src/World;rayTraceBlocks()V");
        target.visitEnd();
        inject.visitEnd();
        method.visitInsn(Opcodes.RETURN);
        method.visitMaxs(0, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    public static void testRefmapRewritesTheTransformersAnnotationStrings() {
        Refmap refmap = new Refmap();
        refmap.add("{\n  \"mappings\": {\n    \"pkg/Transform\": {\n      \"runTick\": \"k()V\",\n"
                + "      \"Lnet/minecraft/src/World;rayTraceBlocks()V\": \"Lfd;a()V\",\n"
                + "      \"\\u003cinit\\u003e()V\": \"\\u003cinit\\u003e()V\"\n    }\n  }\n}");
        byte[] changed = refmap.apply(transformer("pkg/Transform"));
        check(changed != null, "a listed transformer is rewritten");
        ClassNode node = new ClassNode();
        new ClassReader(changed).accept(node, 0);
        AnnotationNode inject = node.methods.get(0).invisibleAnnotations.get(0);
        check(inject.values.get(1).equals(Arrays.asList("k()V")), "method " + inject.values.get(1));
        List<Object> target = ((AnnotationNode) inject.values.get(3)).values;
        check(target.get(1).equals("INVOKE") && target.get(3).equals("Lfd;a()V"), "target " + target);
        check(refmap.apply(transformer("pkg/Other")) == null, "a class the refmap does not list is unchanged");
    }

    public static void testClaimsModsArchivesThatNameTransforms() {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        entries.put("META-INF/MANIFEST.MF", ("Manifest-Version: 1.0\nJarModAgent-Transforms: a.transform\n"
                + "JarModAgent-Refmaps: a-refmap.json\n").getBytes(StandardCharsets.UTF_8));
        Archive transforms = new ArchiveFile("t.jar", null, "0", Archive.Origin.MODS, 0, entries);
        Archive jarMod = new ArchiveFile("j.jar", null, "0", Archive.Origin.JARMODS, 0, entries);
        Archive plain = new ArchiveFile("p.jar", null, "0", Archive.Origin.MODS, 0, new TreeMap<String, byte[]>());
        JarModAgentAdapter adapter = new JarModAgentAdapter();
        check(adapter.classify(transforms, null).owns(), "a mods/ archive with a transform list");
        check(!adapter.classify(jarMod, null).owns(), "jar-mods stay with the jarmod adapter");
        check(!adapter.classify(plain, null).owns(), "an archive without the manifest attribute");
        check(JarModAgentAdapter.attribute(transforms, JarModAgentAdapter.REFMAPS).equals("a-refmap.json"), "refmaps");
    }
}
