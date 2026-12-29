package lazuria.launch;

import static lazuria.launch.ArchiveCheckTests.check;
import static lazuria.launch.ArchiveCheckTests.zip;
import java.nio.file.Files;
import java.nio.file.Path;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/** The same archive must be classified the same way before Fabric starts and after. */
public final class ModEntryTests {
    private ModEntryTests() {
    }

    public static void testBridgeLooksAtDeclaredAndInheritedMethods() throws Exception {
        Path game = Files.createTempDirectory("shape");
        Path mods = Files.createDirectories(game.resolve("mods"));
        Path file = mods.resolve("gear.jar");
        Files.write(file, zip("mod_Gear.class", entry("mod_Gear", false),
                "mod_Gear$Inner.class", entry("mod_Gear$Inner", true)));
        Resolve beta = Resolve.plan(game, false);
        check(beta.ecosystems.containsKey("classic") && beta.mods125.isEmpty(), beta.report("f"));
        Files.write(file, zip("example/mod_Gear.class", type("example/mod_Gear", "Parent", false),
                "Parent.class", entry("Parent", true)));
        Resolve later = Resolve.plan(game, false);
        check(later.mods125.size() == 1, later.report("f"));
        Files.write(file, zip("mod_Gear.class", new byte[] {1, 2}));
        String report = Resolve.plan(game, false).report("f");
        check(report.contains("refused mods.broken gear.jar!mod_Gear.class"), report);
    }

    public static byte[] entry(String name, boolean later) {
        return type(name, "BaseMod", later);
    }

    static byte[] type(String name, String parent, boolean later) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(52, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, name, null, parent, null);
        writer.visitField(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_FINAL, "message", "Ljava/lang/String;", null, "getVersion").visitEnd();
        if (later) {
            writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "getVersion", "()Ljava/lang/String;", null, null).visitEnd();
            writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT, "load", "()V", null, null).visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }
}
