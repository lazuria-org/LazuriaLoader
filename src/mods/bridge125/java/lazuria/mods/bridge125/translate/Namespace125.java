package lazuria.mods.bridge125.translate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.Severity;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Class ownership between 1.2.5 archives and classic mods (docs/resolver/classes.md, "Class ownership"; rule
 * {@code classes.era125-namespace}). A classic pack ships Beta builds of BuildCraft and RedPower under the class names
 * their 1.2.5 builds use, and one class loader holds one class per name: one of the two would run the other's
 * code. A 1.2.5 archive with a class a classic archive (a jar-mod, a Beta ModLoader mod) also has moves its
 * classes under {@link #PREFIX}, and so does each 1.2.5 archive that shares a named package with a moved one
 * (package access crosses archives: BuildCraft's modules and core share {@code buildcraft/}). The references of
 * the 1.2.5 archives, and their string constants that spell a moved class (dotted or slashed, as
 * {@code Class.forName} and {@code isModLoaded} take them), follow. A 1.2.5 game class an archive carries keeps
 * its name. Without a collision nothing moves.
 */
public final class Namespace125 {
    /** The package the moved classes go under. */
    static final String PREFIX = "era125/";

    private final Map<String, String> moves;

    public Namespace125(Map<String, String> moves) {
        this.moves = moves;
    }

    /** The namespace of the claimed 1.2.5 archives beside the context's classic archives; logs each move. */
    public static Namespace125 of(AdapterContext context, Predicate<String> game) {
        Map<String, Set<String>> era = new LinkedHashMap<>();
        for (Archive archive : context.claimed()) {
            era.put(archive.fileName(), classes(archive));
        }
        Set<String> classic = new HashSet<>();
        for (Archive archive : context.archives()) {
            String owner = context.ownerOf(archive);
            if (archive.origin() == Archive.Origin.JARMODS || "modloader".equals(owner) || "jarmod".equals(owner)) {
                classic.addAll(classes(archive));
            }
        }
        Map<String, List<String>> why = new TreeMap<>();
        Namespace125 space = new Namespace125(moves(era, classic, game, why));
        for (Map.Entry<String, List<String>> e : why.entrySet()) {
            context.diagnostics().log(Severity.INFO, "classes.era125-namespace: " + e.getKey() + " moves its classes"
                    + " under " + PREFIX + (e.getValue().isEmpty() ? ", sharing a package with a moved archive"
                    : "; " + e.getValue().size() + " collide with classic mods, first " + e.getValue().get(0)));
        }
        return space;
    }

    /**
     * Each moved class to its new name.
     *
     * @param era the 1.2.5 archives' class names, by archive
     * @param classic the classic archives' class names
     * @param game whether a name is a 1.2.5 game class
     * @param why filled with each moved archive's colliding classes (empty when it moves for a shared package)
     */
    public static Map<String, String> moves(Map<String, Set<String>> era, Set<String> classic, Predicate<String> game,
            Map<String, List<String>> why) {
        Set<String> packages = new HashSet<>();
        for (boolean grew = true; grew;) {
            grew = false;
            for (Map.Entry<String, Set<String>> e : era.entrySet()) {
                if (why.containsKey(e.getKey())) {
                    continue;
                }
                List<String> collide = new ArrayList<>();
                boolean shared = false;
                for (String name : e.getValue()) {
                    if (!game.test(name) && classic.contains(name)) {
                        collide.add(name);
                    }
                    shared |= !game.test(name) && !packageOf(name).isEmpty() && packages.contains(packageOf(name));
                }
                if (collide.isEmpty() && !shared) {
                    continue;
                }
                why.put(e.getKey(), collide);
                for (String name : e.getValue()) {
                    if (!game.test(name) && !packageOf(name).isEmpty()) {
                        packages.add(packageOf(name));
                    }
                }
                grew = true;
            }
        }
        Map<String, String> out = new TreeMap<>();
        for (String archive : why.keySet()) {
            for (String name : era.get(archive)) {
                if (!game.test(name)) {
                    out.put(name, PREFIX + name);
                }
            }
        }
        return out;
    }

    boolean isEmpty() {
        return moves.isEmpty();
    }

    /** A class name, moved when it moves. */
    String name(String name) {
        return moves.getOrDefault(name, name);
    }

    /** Class names, each moved when it moves. */
    public List<String> names(List<String> names) {
        List<String> out = new ArrayList<>();
        for (String name : names) {
            out.add(name(name));
        }
        return out;
    }

    /** An archive's entries with its classes moved: renamed, and their references and class name strings too. */
    public SortedMap<String, byte[]> entries(SortedMap<String, byte[]> entries) {
        if (moves.isEmpty()) {
            return entries;
        }
        SortedMap<String, byte[]> out = new TreeMap<>();
        for (Map.Entry<String, byte[]> e : entries.entrySet()) {
            boolean type = e.getKey().endsWith(".class") && !e.getKey().startsWith("META-INF/");
            out.put(type ? name(e.getKey().substring(0, e.getKey().length() - 6)) + ".class" : e.getKey(),
                    type ? bytes(e.getValue()) : e.getValue());
        }
        return out;
    }

    /** Classes by name, with the moves applied. */
    public Map<String, byte[]> classes(Map<String, byte[]> classes) {
        if (moves.isEmpty()) {
            return classes;
        }
        Map<String, byte[]> out = new java.util.HashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            out.put(name(e.getKey()), bytes(e.getValue()));
        }
        return out;
    }

    /** One class with its references to moved classes, and the strings that spell one, moved. */
    byte[] bytes(byte[] bytes) {
        ClassWriter writer = new ClassWriter(0);
        new ClassReader(bytes).accept(new ClassRemapper(writer, new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                return moves.getOrDefault(internalName, internalName);
            }

            @Override
            public Object mapValue(Object value) {
                if (value instanceof String) {
                    String text = (String) value;
                    String moved = moves.get(text.replace('.', '/'));
                    if (moved != null) {
                        return text.indexOf('/') >= 0 ? moved : moved.replace('/', '.');
                    }
                }
                return super.mapValue(value);
            }
        }), 0);
        return writer.toByteArray();
    }

    private static Set<String> classes(Archive archive) {
        Set<String> out = new TreeSet<>();
        for (String entry : archive.entries()) {
            if (entry.endsWith(".class") && !entry.startsWith("META-INF/")) {
                out.add(entry.substring(0, entry.length() - 6));
            }
        }
        return out;
    }

    private static String packageOf(String name) {
        int slash = name.lastIndexOf('/');
        return slash < 0 ? "" : name.substring(0, slash);
    }
}
