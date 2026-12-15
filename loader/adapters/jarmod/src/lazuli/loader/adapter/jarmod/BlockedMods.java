package lazuli.loader.adapter.jarmod;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Beta's ModLoader lists its {@code mods/} folder itself, adds each archive to the class path and loads the
 * {@code mod_} classes it finds there. An archive the resolver's plan does not load (the same mod in another
 * ecosystem, loader/docs/RESOLVER.md) is left out of that listing, as discovery leaves it out: its classes are
 * never defined, and ModLoader never asks for them. So is a 1.2.5 archive, which the 1.2.5 bridge starts from its
 * translated copy: listed, Beta's ModLoader loaded the archive's own untranslated {@code mod_} class when no
 * jar-mod class has its name (Thaumcraft's {@code mod_ThaumCraft} named Forge 1.2.5's interfaces and stopped the
 * start).
 */
public final class BlockedMods {
    static final String PROPERTY = "lazuli.loader.resolve.blocked";

    private BlockedMods() {
    }

    /** Whether the plan blocks any archive, or a 1.2.5 archive is in {@code mods/}: only then is the listing changed. */
    static boolean any(File mods) {
        File[] all = mods.listFiles();
        boolean era125 = false;
        for (File file : all == null ? new File[0] : all) {
            era125 |= era125(file);
        }
        return era125 || !System.getProperty(PROPERTY, "").isEmpty();
    }

    /** {@code folder.listFiles()} without the archives the plan does not load. */
    public static File[] listLoaded(File folder) {
        File[] all = folder.listFiles();
        if (all == null) {
            return null;
        }
        List<String> blocked = Arrays.asList(System.getProperty(PROPERTY, "").split(File.pathSeparator));
        List<File> out = new ArrayList<>();
        for (File file : all) {
            if (!blocked.contains(file.toPath().toAbsolutePath().normalize().toString()) && !era125(file)) {
                out.add(file);
            }
        }
        return out.toArray(new File[0]);
    }

    /** Whether an archive is a 1.2.5 mod: a root {@code mod_} class of the 1.2.5 shape, which declares getVersion(). */
    static boolean era125(File file) {
        if (!file.isFile() || !(file.getName().endsWith(".zip") || file.getName().endsWith(".jar"))) {
            return false;
        }
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file)) {
            for (java.util.Enumeration<? extends java.util.zip.ZipEntry> e = zip.entries(); e.hasMoreElements();) {
                java.util.zip.ZipEntry entry = e.nextElement();
                String name = entry.getName();
                if (name.startsWith("mod_") && name.endsWith(".class") && name.indexOf('/') < 0 && name.indexOf('$') < 0) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream in = zip.getInputStream(entry)) {
                        byte[] buffer = new byte[8192];
                        for (int n = in.read(buffer); n >= 0; n = in.read(buffer)) {
                            bytes.write(buffer, 0, n);
                        }
                    }
                    return new String(bytes.toByteArray(), java.nio.charset.StandardCharsets.ISO_8859_1).contains("getVersion");
                }
            }
        } catch (java.io.IOException unreadable) {
            return false;
        }
        return false;
    }

    /** Sends ModLoader's {@code File.listFiles()} calls here; {@code null} when it has none. */
    static byte[] transform(String name, byte[] bytes) {
        boolean[] changed = {false};
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, d, s, e)) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String method, String desc, boolean itf) {
                        if (op == Opcodes.INVOKEVIRTUAL && owner.equals("java/io/File") && method.equals("listFiles")
                                && desc.equals("()[Ljava/io/File;")) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "lazuli/loader/adapter/jarmod/BlockedMods",
                                    "listLoaded", "(Ljava/io/File;)[Ljava/io/File;", false);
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
