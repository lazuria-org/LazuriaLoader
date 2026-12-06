package lazuli.loader.host.ornithe.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeSet;
import lazuli.loader.core.archive.Jars;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Writes the bridge's empty mixin, {@code lazuli/loader/host/ornithe/mixin/GameClasses}, naming
 * every class of a remapped game JAR as a target, plus any loader class a jar-mod may replace:
 * {@code MixinTargets GAME_JAR OUT_CLASS [CLASS...]}. The class file is version 49 like the game's,
 * so applying it never raises a target's class file version.
 */
public final class MixinTargets {
    private static final int PRIORITY = 2_000_000_000;

    private MixinTargets() {
    }

    public static void main(String[] args) throws IOException {
        Map<String, byte[]> game = Jars.read(Paths.get(args[0]));
        TreeSet<String> targets = new TreeSet<>();
        for (String entry : game.keySet()) {
            if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                targets.add(entry.substring(0, entry.length() - 6).replace('/', '.'));
            }
        }
        for (int i = 2; i < args.length; i++) {
            targets.add(args[i].replace('/', '.'));
        }
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V1_5, Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_SUPER,
                "lazuli/loader/host/ornithe/mixin/GameClasses", null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor names = mixin.visitArray("targets");
        for (String target : targets) {
            names.visit(null, target);
        }
        names.visitEnd();
        mixin.visit("priority", PRIORITY);
        mixin.visitEnd();
        writer.visitEnd();
        Path out = Paths.get(args[1]);
        Files.createDirectories(out.toAbsolutePath().getParent());
        Files.write(out, writer.toByteArray());
    }
}
