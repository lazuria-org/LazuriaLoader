package lazuria.mods.bridge125;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import lazuria.mods.bridge125.translate.Api125;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * A 1.2.5 copy of a mod installed in another ecosystem too keeps its files apart, as if it were alone
 * (docs/resolver/same-mod.md, "The same mod", rule {@code mods.copy-files}). The resolver names those copies' archives
 * in {@value #PROPERTY}; in their translated classes the game's folder ({@code Minecraft.getMinecraftDir()} and
 * {@code mcDataDir}, which the translation sends to {@code api/era/Worlds}) becomes {@code era125/} in it
 * ({@code Worlds.ownDirectory}, {@code Worlds.ownGameDir}). Every other 1.2.5 archive keeps the game's folder: a
 * mod alone, and the ones that only carry a copy's API (Forestry scans the game's {@code mods/}).
 */
final class OwnFolders {
    /** Set by the launch's plan: the archives, absolute, separated by the path separator. */
    static final String PROPERTY = "lazuria.resolve.own-folders";
    private static final String WORLDS = Api125.ROOT + "era/Worlds";

    private OwnFolders() {
    }

    /** Whether the plan gives the installed archive its own folder. */
    static boolean own(Path archive) {
        String abs = archive.toAbsolutePath().normalize().toString();
        return Arrays.asList(System.getProperty(PROPERTY, "").split(java.io.File.pathSeparator)).contains(abs);
    }

    /** The translated archive's entries, in place, when the plan gives the installed archive its own folder. */
    static void keepApart(lazuria.api.AdapterContext context, lazuria.api.Archive archive,
            Map<String, byte[]> entries) {
        if (own(archive.path())) {
            keepApart(entries);
            context.diagnostics().log(lazuria.api.Severity.INFO, "mods.copy-files: " + archive.fileName()
                    + " keeps its files in era125/");
        }
    }

    /** Sends each class's asks for the game's folder to its own folder, in place. */
    static void keepApart(Map<String, byte[]> entries) {
        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            if (entry.getKey().endsWith(".class")) {
                entry.setValue(keepApart(entry.getValue()));
            }
        }
    }

    static byte[] keepApart(byte[] bytes) {
        boolean[] changed = {false};
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String member, String type, boolean itf) {
                        String own = !owner.equals(WORLDS) ? null : member.equals("runDirectory") ? "ownDirectory"
                                : member.equals("gameDir") ? "ownGameDir" : null;
                        changed[0] |= own != null;
                        super.visitMethodInsn(opcode, owner, own == null ? member : own, type, itf);
                    }
                };
            }
        }, 0);
        return changed[0] ? writer.toByteArray() : bytes;
    }
}
