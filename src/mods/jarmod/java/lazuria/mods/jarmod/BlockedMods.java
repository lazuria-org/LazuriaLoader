package lazuria.mods.jarmod;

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
 * ecosystem, docs/resolver/README.md) is left out of that listing, as discovery leaves it out: its classes are
 * never defined, and ModLoader never asks for them. So is each archive the 1.2.5 bridge claims, which it starts
 * from its translated copy: listed, Beta's ModLoader loaded the archive's own untranslated {@code mod_} class when no
 * jar-mod class has its name (Thaumcraft's {@code mod_ThaumCraft} named Forge 1.2.5's interfaces and stopped the
 * start). So is each jar-mod the player put in {@code mods/}, whose mod class ModLoader finds in the game itself: it
 * would start twice. The listing is filtered after ModLoader reads it, so a mod that redirects that read (ModLoaderFix's
 * sorted listing) keeps its redirect; with neither set the listing is left alone.
 */
public final class BlockedMods {
    static final String PROPERTY = "lazuria.resolve.blocked";
    /** The archives the 1.2.5 bridge claims and the jar-mods, absolute paths separated by the path separator. */
    static final String ELSEWHERE = "lazuria.jarmod.started-elsewhere";
    private static final String LISTING = "(Ljava/io/File;)[Ljava/io/File;";

    private BlockedMods() {
    }

    /**
     * Keeps the archives something else starts for {@link #listLoaded}; whether the plan blocks an archive or there is
     * one of those: only then is the listing changed.
     */
    static boolean carry(java.util.Collection<java.nio.file.Path> elsewhere) {
        StringBuilder value = new StringBuilder();
        for (java.nio.file.Path path : elsewhere) {
            value.append(value.length() == 0 ? "" : File.pathSeparator).append(path.toAbsolutePath().normalize());
        }
        if (value.length() > 0) {
            System.setProperty(ELSEWHERE, value.toString());
        }
        return value.length() > 0 || !System.getProperty(PROPERTY, "").isEmpty();
    }

    /** ModLoader's listing of {@code mods/} without the archives the plan does not load or something else starts. */
    public static File[] listLoaded(File[] all) {
        if (all == null) {
            return null;
        }
        List<String> left = new ArrayList<>(Arrays.asList(System.getProperty(PROPERTY, "").split(File.pathSeparator)));
        left.addAll(Arrays.asList(System.getProperty(ELSEWHERE, "").split(File.pathSeparator)));
        List<File> out = new ArrayList<>();
        for (File file : all) {
            if (!left.contains(file.toPath().toAbsolutePath().normalize().toString())) {
                out.add(file);
            }
        }
        return out.toArray(new File[0]);
    }

    /**
     * Filters each listing ModLoader reads, {@code File.listFiles()} or a mod's redirect of it (a static
     * {@code (File)File[]}, ModLoaderFix's {@code sortMods}), through {@link #listLoaded}; {@code null} when it has none.
     */
    static byte[] transform(String name, byte[] bytes) {
        boolean[] changed = {false};
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String n, String d, String s, String[] e) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, n, d, s, e)) {
                    @Override
                    public void visitMethodInsn(int op, String owner, String method, String desc, boolean itf) {
                        super.visitMethodInsn(op, owner, method, desc, itf);
                        boolean listing = op == Opcodes.INVOKEVIRTUAL && owner.equals("java/io/File")
                                && method.equals("listFiles") && desc.equals("()[Ljava/io/File;");
                        boolean redirect = op == Opcodes.INVOKESTATIC && desc.equals(LISTING)
                                && !owner.equals("lazuria/mods/jarmod/BlockedMods");
                        if (listing || redirect) {
                            changed[0] = true;
                            super.visitMethodInsn(Opcodes.INVOKESTATIC, "lazuria/mods/jarmod/BlockedMods",
                                    "listLoaded", "([Ljava/io/File;)[Ljava/io/File;", false);
                        }
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : null;
    }
}
