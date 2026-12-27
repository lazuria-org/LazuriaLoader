package lazuria.mods.bridge125.translate;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * A mod's optional integration with a mod that is not installed. Forge 1.2.5 loads a class when code
 * first names it; IC2 reaches its BuildCraft and CraftGuide modules only through
 * {@code ClassLoader.loadClass} with a name it builds, catches the failure and goes on without them. Such
 * a class is never loaded unless its mod is there, so it is not a finding: it is left out of the
 * translated archive, and a class loader asked for it fails as Forge's did.
 *
 * <p>Left out: a class of the archive that no {@code mod_*} class of the 1.2.5 archives reaches by naming
 * it, directly or through classes it names, and that names a class no archive, the game, the bridge or
 * the platform has ({@code bridge125.library}); then each such unreached class that names a class left
 * out. A class the mods reach keeps its findings.
 */
final class Optional125 {
    private Optional125() {
    }

    /**
     * The classes to leave out, in 1.2.5 names.
     *
     * @param classes the archive's classes by 1.2.5 name
     * @param others the classes of the other 1.2.5 archives beside it
     * @param roots the {@code mod_*} classes of the archive
     * @param problems each class's findings ({@code code\tclass\tmessage})
     */
    static SortedSet<String> unloaded(Map<String, byte[]> classes, Map<String, byte[]> others, List<String> roots,
            Map<String, ? extends Collection<String>> problems) {
        SortedSet<String> out = new TreeSet<>();
        for (Map.Entry<String, ? extends Collection<String>> e : problems.entrySet()) {
            for (String problem : e.getValue()) {
                if (problem.startsWith("bridge125.library\t")) {
                    out.add(e.getKey());
                }
            }
        }
        if (out.isEmpty()) {
            return out;
        }
        Set<String> reached = reached(classes, others, roots);
        out.removeAll(reached);
        Map<String, Set<String>> refs = new java.util.HashMap<>();
        for (boolean grew = !out.isEmpty(); grew;) {
            grew = false;
            for (Map.Entry<String, byte[]> e : classes.entrySet()) {
                if (!reached.contains(e.getKey()) && !out.contains(e.getKey()) && !java.util.Collections.disjoint(
                        refs.computeIfAbsent(e.getKey(), n -> named(e.getValue())), out)) {
                    grew |= out.add(e.getKey());
                }
            }
        }
        return out;
    }

    /** The archive's classes the mod classes of the 1.2.5 archives name, directly or through each other. */
    private static Set<String> reached(Map<String, byte[]> classes, Map<String, byte[]> others, List<String> roots) {
        Set<String> seen = new TreeSet<>();
        Deque<String> queue = new ArrayDeque<>(roots);
        for (String other : others.keySet()) {
            if (other.substring(other.lastIndexOf('/') + 1).startsWith("mod_")) {
                queue.add(other);
            }
        }
        while (!queue.isEmpty()) {
            String name = queue.poll();
            byte[] bytes = classes.containsKey(name) ? classes.get(name) : others.get(name);
            if (bytes != null && seen.add(name)) {
                queue.addAll(named(bytes));
            }
        }
        seen.retainAll(classes.keySet());
        return seen;
    }

    /** The classes a class file names: its parents, fields, signatures, instructions and constants. */
    private static Set<String> named(byte[] bytes) {
        Set<String> out = new TreeSet<>();
        Remapper recorder = new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                out.add(internalName);
                return internalName;
            }
        };
        ClassVisitor bodies = new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature,
                    String[] exceptions) {
                return new MethodVisitor(Opcodes.ASM9) {
                };
            }
        };
        new ClassReader(bytes).accept(new ClassRemapper(bodies, recorder), ClassReader.SKIP_FRAMES);
        return out;
    }
}
