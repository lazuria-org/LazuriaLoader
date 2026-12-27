package lazuli.loader.adapter.modloader;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.LoaderException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** What both sides of the modloader adapter read from archives, and the pass-through of mod archives. */
public final class ModArchives {
    private ModArchives() {
    }

    /**
     * The Beta ModLoader {@code mod_*} classes at an archive's root, in entry order. A class that
     * declares {@code load()} and {@code getVersion()} has the 1.2.5 BaseMod shape: it belongs to a
     * later adapter (the 1.2.5 bridge) and is left out, and so is a nested class ({@code mod_X$1}),
     * which is never a mod.
     */
    public static List<String> modClasses(Archive archive) {
        List<String> out = new ArrayList<>();
        for (String entry : archive.entries()) {
            if (entry.startsWith("mod_") && entry.endsWith(".class") && entry.indexOf('/') < 0
                    && entry.indexOf('$') < 0 && !baseMod125(archive, entry)) {
                out.add(entry.substring(0, entry.length() - 6));
            }
        }
        return out;
    }

    /** Whether a jar-mod carries the player's own ModLoader: {@code ModLoader} and {@code BaseMod} at its root. */
    public static boolean originalModLoader(List<Archive> archives) {
        for (Archive archive : archives) {
            if (archive.origin() == Archive.Origin.JARMODS && archive.has("ModLoader.class")
                    && archive.has("BaseMod.class")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Puts mod archives on the class path in runtime names, as the original ModLoader expects to
     * find them: it loads every root {@code mod_*} class its mods folder holds by name. Their
     * reflective lookups of official names go through the mappings.
     */
    public static void passThrough(AdapterContext context, List<Archive> archives) {
        TreeSet<String> classes = new TreeSet<>();
        try {
            for (Archive archive : archives) {
                Archive remapped = context.mappings().remap(archive, "official");
                context.classPath().add(remapped);
                for (String entry : remapped.entries()) {
                    if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                        classes.add(entry.substring(0, entry.length() - 6));
                    }
                }
            }
        } catch (IOException error) {
            throw context.diagnostics().fatal("modloader.remap", "mods", error.toString());
        }
        ClassTransform reflection = context.mappings().reflectionNames("official");
        if (reflection != null && !classes.isEmpty()) {
            context.transforms().register("reflection-names", ClassTransform.Phase.PATCH, 0,
                    ClassTransform.Scope.MOD, classes, reflection);
        }
    }

    /**
     * Whether a {@code mod_*} class has the 1.2.5 ModLoader/Forge {@code BaseMod} shape: it, or a
     * parent class of the same archive, declares {@code load()V} and {@code getVersion()Ljava/lang/String;}.
     * Such archives are the 1.2.5 bridge's; every other {@code mod_*} class is a Beta ModLoader mod.
     */
    public static boolean baseMod125(Archive archive, String entry) {
        boolean[] found = new boolean[2];
        String type = entry;
        try {
            for (int depth = 0; type != null && archive.has(type) && depth < 16; depth++) {
                ClassReader reader = new ClassReader(archive.read(type));
                type = reader.getSuperName() == null ? null : reader.getSuperName() + ".class";
                reader.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                            String[] exceptions) {
                        found[0] |= name.equals("load") && desc.equals("()V");
                        found[1] |= name.equals("getVersion") && desc.equals("()Ljava/lang/String;");
                        return null;
                    }
                }, ClassReader.SKIP_CODE);
            }
        } catch (IOException error) {
            throw new LoaderException("modloader.read", archive.fileName() + "!" + entry, error);
        }
        return found[0] && found[1];
    }
}
