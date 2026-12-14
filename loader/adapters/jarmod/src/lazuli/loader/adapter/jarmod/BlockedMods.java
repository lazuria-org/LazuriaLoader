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
 * never defined, and ModLoader never asks for them.
 */
public final class BlockedMods {
    static final String PROPERTY = "lazuli.loader.resolve.blocked";

    private BlockedMods() {
    }

    /** Whether the plan blocks any archive: only then is ModLoader's listing changed. */
    static boolean any() {
        return !System.getProperty(PROPERTY, "").isEmpty();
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
            if (!blocked.contains(file.toPath().toAbsolutePath().normalize().toString())) {
                out.add(file);
            }
        }
        return out.toArray(new File[0]);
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
