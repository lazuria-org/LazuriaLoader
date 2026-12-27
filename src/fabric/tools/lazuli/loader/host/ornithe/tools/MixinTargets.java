package lazuli.loader.host.ornithe.tools;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.TreeSet;
import lazuli.loader.core.archive.Jars;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Writes the bridge's empty mixins for one namespace, {@code mixin/GameClasses<SUFFIX>} naming
 * every class of a game JAR and {@code mixin/GameInterfaces<SUFFIX>} naming its interfaces, plus
 * the root classes and interfaces of loader archives a jar-mod may replace, and the list of the
 * game's own classes, {@code game-classes-<namespace>.txt}: {@code MixinTargets GAME_JAR OUT_DIR
 * SUFFIX [LOADER_JAR...]} (suffix empty for intermediary, {@code Official}). The class files are version 49 like
 * the game's, so applying them never raises a target's class file version.
 */
public final class MixinTargets {
    private static final int PRIORITY = 2_000_000_000;

    private MixinTargets() {
    }

    public static void main(String[] args) throws IOException {
        Map<String, byte[]> game = Jars.read(Paths.get(args[0]));
        TreeSet<String> classes = new TreeSet<>();
        TreeSet<String> interfaces = new TreeSet<>();
        for (Map.Entry<String, byte[]> entry : game.entrySet()) {
            String name = entry.getKey();
            if (name.endsWith(".class") && !name.startsWith("META-INF/")) {
                boolean isInterface = (new ClassReader(entry.getValue()).getAccess() & Opcodes.ACC_INTERFACE) != 0;
                (isInterface ? interfaces : classes).add(name.substring(0, name.length() - 6).replace('/', '.'));
            }
        }
        StringBuilder list = new StringBuilder();
        TreeSet<String> all = new TreeSet<>(classes);
        all.addAll(interfaces);
        for (String target : all) {
            list.append(target.replace('.', '/')).append('\n');
        }
        for (int i = 3; i < args.length; i++) {
            for (Map.Entry<String, byte[]> entry : Jars.read(Paths.get(args[i])).entrySet()) {
                String name = entry.getKey();
                if (name.endsWith(".class") && name.indexOf('/') < 0) {
                    boolean isInterface = (new ClassReader(entry.getValue()).getAccess() & Opcodes.ACC_INTERFACE) != 0;
                    (isInterface ? interfaces : classes).add(name.substring(0, name.length() - 6));
                }
            }
        }
        Path dir = Paths.get(args[1]);
        Files.createDirectories(dir.resolve("mixin"));
        Files.write(dir.resolve("mixin/GameClasses" + args[2] + ".class"), mixin("GameClasses" + args[2], classes, false));
        Files.write(dir.resolve("mixin/GameInterfaces" + args[2] + ".class"),
                mixin("GameInterfaces" + args[2], interfaces, true));
        String namespace = args[2].isEmpty() ? "intermediary" : args[2].toLowerCase(java.util.Locale.ROOT);
        Files.write(dir.resolve("game-classes-" + namespace + ".txt"),
                list.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** An empty mixin naming targets; Mixin wants an interface mixin for interface targets. */
    private static byte[] mixin(String simple, TreeSet<String> targets, boolean isInterface) {
        ClassWriter writer = new ClassWriter(0);
        int access = Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT | (isInterface ? Opcodes.ACC_INTERFACE : Opcodes.ACC_SUPER);
        writer.visit(Opcodes.V1_5, access, "lazuli/loader/host/ornithe/mixin/" + simple, null, "java/lang/Object", null);
        AnnotationVisitor mixin = writer.visitAnnotation("Lorg/spongepowered/asm/mixin/Mixin;", false);
        AnnotationVisitor names = mixin.visitArray("targets");
        for (String target : targets) {
            names.visit(null, target);
        }
        names.visitEnd();
        mixin.visit("priority", PRIORITY);
        mixin.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
