package lazuli.loader.adapter.jarmod;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The game's files a jar-mod replaced: a texture, the language file. In the merged JAR the jar-mod's copy is the
 * only one; here the game's archive comes first on the class path and its copy would win. So a class's
 * {@code Class.getResource} and {@code getResourceAsStream} of such a file answer the jar-mod's copy, in
 * {@code lazuli-jarmods.jar}.
 */
public final class JarModResources {
    private static final String SELF = JarModResources.class.getName().replace('.', '/');
    private static final String U = "net/minecraft/unmapped/C_";
    /** The game's classes that read a file: font, texture packs, language, title, colours, achievements, clock, compass. */
    private static final String[] READERS = {"85717331", "41722834", "77279411", "95462098", "63264769", "74530968",
        "43134216", "16154270", "11625250", "23014920", "29526590", "55615542"};
    private static volatile Map<String, URL> replaced = new TreeMap<>();

    private JarModResources() {
    }

    /** The entries that are no class and that {@code game} holds with other bytes; their places in the archive. */
    static Map<String, URL> differing(Map<String, byte[]> added, ClassLoader game, URL archive) throws IOException {
        Map<String, URL> out = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : added.entrySet()) {
            String name = entry.getKey();
            if (name.endsWith(".class") || name.endsWith("/") || name.startsWith("META-INF/") || game == null) {
                continue;
            }
            try (InputStream own = game.getResourceAsStream(name)) {
                if (own != null && !Arrays.equals(all(own), entry.getValue())) {
                    out.put(name, new URL("jar:" + archive + "!/" + name));
                }
            }
        }
        return out;
    }

    /** Registers the reads of the game's, the jar-mods' and the mods' classes, when a jar-mod replaced a file. */
    static void register(lazuli.loader.spi.AdapterContext context, Map<String, URL> files, Set<String> jarModClasses) {
        replace(files);
        if (files.isEmpty()) {
            return;
        }
        context.diagnostics().report(Severity.INFO, "jarmod.resources", files.size() + " files",
                "the jar-mods' copies stand for the game's: " + files.keySet());
        Set<String> game = new TreeSet<>(jarModClasses);
        for (String reader : READERS) {
            game.add(context.mappings().mapClass("intermediary", U + reader));
        }
        context.transforms().register("jar-mod-resources", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.GAME, game,
                JarModResources::transform);
        context.transforms().register("jar-mod-resources-mods", ClassTransform.Phase.PATCH, 0, ClassTransform.Scope.MOD,
                null, JarModResources::transform);
    }

    static void replace(Map<String, URL> files) {
        replaced = files;
    }

    private static byte[] all(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    /** {@code type.getResource(name)}, the jar-mod's copy of a file it replaced. */
    public static URL resource(Class<?> type, String name) {
        URL file = name == null ? null : replaced.get(path(type, name));
        return file != null ? file : type.getResource(name);
    }

    /** {@code type.getResourceAsStream(name)}, the jar-mod's copy of a file it replaced. */
    public static InputStream stream(Class<?> type, String name) {
        URL file = name == null ? null : replaced.get(path(type, name));
        try {
            return file != null ? file.openStream() : type.getResourceAsStream(name);
        } catch (IOException gone) {
            return type.getResourceAsStream(name);
        }
    }

    private static String path(Class<?> type, String name) {
        if (name.startsWith("/")) {
            return name.substring(1);
        }
        String folder = type.getName().replace('.', '/');
        return folder.substring(0, folder.lastIndexOf('/') + 1) + name;
    }

    /** Sends a class's resource reads here; {@code null} when it has none. */
    static byte[] transform(String className, byte[] bytes) {
        boolean[] changed = {false};
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, d, s, e)) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String method, String desc, boolean itf) {
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/Class")
                                && method.startsWith("getResource")) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, SELF, method.equals("getResource") ? "resource"
                                    : "stream", desc.replace("(", "(Ljava/lang/Class;"), false);
                            return;
                        }
                        super.visitMethodInsn(op, owner, method, desc, itf);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }
}
