package lazuli.loader.adapter.jarmod;

import java.net.URL;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * The code source jar-mod classes report. In a merged-JAR launch every jar-mod class lives in the
 * game JAR, in the game directory, and loaders such as the server's ModLoader find their mods
 * folder and scan their own classes from there. The jarmod adapter writes the jar-mod classes to
 * {@code lazuli-jarmods.jar} in the game directory, and {@link #transform} sends the jar-mod
 * classes' {@code Class.getProtectionDomain()} here, so they see that archive as their code source. A classic
 * mod of {@code mods/} asks here too ({@link #seenFromMods}): the game's and the jar-mods' classes answer one
 * archive, the merged JAR, so a mod that tells mods apart by their archive (BlockHelper's mod names) finds the
 * jar-mods in the game.
 */
public final class JarModSource {
    private static volatile URL location;
    private static volatile java.util.Set<String> merged = Collections.emptySet();
    private static final Map<Class<?>, ProtectionDomain> DOMAINS = Collections.synchronizedMap(new WeakHashMap<>());

    private JarModSource() {
    }

    static void locate(URL archive, java.util.Set<String> jarModClasses) {
        location = archive;
        merged = jarModClasses;
    }

    /** {@code type.getProtectionDomain()} as a mod in {@code mods/} sees it. */
    public static ProtectionDomain seenFromMods(Class<?> type) {
        String name = type.getName();
        return name.startsWith("net.minecraft.") || merged.contains(name.replace('.', '/')) ? protectionDomain(type)
                : type.getProtectionDomain();
    }

    /** {@code type.getProtectionDomain()} with the jar-mod archive as its code source. */
    public static ProtectionDomain protectionDomain(Class<?> type) {
        ProtectionDomain own = type.getProtectionDomain();
        if (location == null) {
            return own;
        }
        return DOMAINS.computeIfAbsent(type, t -> new ProtectionDomain(new CodeSource(location, (Certificate[]) null),
                own.getPermissions(), t.getClassLoader(), own.getPrincipals()));
    }

    /** Rewrites a class's {@code Class.getProtectionDomain()} calls; {@code null} when it has none. */
    static byte[] transform(String name, byte[] bytes) {
        return transform(bytes, "protectionDomain");
    }

    /** The same for a class of a mod in {@code mods/}; {@code null} when it has none. */
    static byte[] transformMod(String name, byte[] bytes) {
        return transform(bytes, "seenFromMods");
    }

    private static byte[] transform(byte[] bytes, String answer) {
        boolean[] changed = {false};
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, d, s, e)) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String method, String desc, boolean itf) {
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals("java/lang/Class")
                                && method.equals("getProtectionDomain")) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "lazuli/loader/adapter/jarmod/JarModSource",
                                    answer, "(Ljava/lang/Class;)Ljava/security/ProtectionDomain;", false);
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
