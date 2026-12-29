import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Whether each field and method the translated 1.2.5 mods name is there as the game runs: looked for as the JVM does, by
 * name and type, from the class named up through its parents. The translator's own check goes by the 1.2.5 names; this
 * one reads what it wrote. Thaumcraft's monolith named a field of its block entity by its 1.2.5 name, for the mod had a
 * number of that name, and never opened.
 *
 * <pre>
 * java -cp local/loader-deps/asm-9.10.1.jar src/playtest/probes/accept/ReferencesAudit.java GAME_DIR JAR...
 * java ... ReferencesAudit.java --between GAME_DIR OTHER_GAME_DIR
 * </pre>
 *
 * <p>The jars are those of the loader, of LWJGL, of the jar-mods and of the game, the first that has a class first. The
 * second form names each reference that is another in the other run's translation, at the same place.
 */
public final class ReferencesAudit {
    private final Map<String, byte[]> classes = new HashMap<>();
    /** The class's archive, of the translated ones alone. */
    private final Map<String, String> archives = new TreeMap<>();
    private final Map<String, Shape> shapes = new HashMap<>();

    private static final class Shape {
        String parent;
        String[] interfaces = {};
        final Set<String> members = new java.util.HashSet<>();
    }

    private ReferencesAudit() {
    }

    public static void main(String[] args) throws IOException {
        if (args[0].equals("--between")) {
            between(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        ReferencesAudit audit = new ReferencesAudit();
        audit.run(Path.of(args[0]));
        for (int i = 1; i < args.length; i++) {
            audit.read(Path.of(args[i]), "");
        }
        int[] asked = {0};
        Map<String, Set<String>> missing = new TreeMap<>();
        audit.archives.forEach((type, archive) -> each(audit.classes.get(type), (place, kind, member) -> {
            asked[0]++;
            String lacks = audit.lacks(member);
            if (lacks != null) {
                missing.computeIfAbsent(archive + " " + lacks, key -> new TreeSet<>()).add(type + "." + place);
            }
        }));
        missing.forEach((what, where) -> System.out.println(what + " in " + where));
        System.out.println(asked[0] + " references of " + audit.archives.size() + " classes, " + missing.size() + " not there");
        System.exit(missing.isEmpty() ? 0 : 1);
    }

    /** The jars a run had on its class path, which its log names: {@code classpath <archive>@1.2.5><names> as <jar>}. */
    private void run(Path game) throws IOException {
        for (String line : Files.readAllLines(game.resolve("lazuria-loader.log"), java.nio.charset.StandardCharsets.ISO_8859_1)) {
            int as = line.lastIndexOf(" as ");
            if (line.startsWith("classpath ") && as > 0 && line.endsWith(".jar")) {
                String name = line.substring("classpath ".length(), as);
                boolean mod = name.contains("@1.2.5>");
                read(game.resolve(".lazuria/classpath").resolve(line.substring(as + 4)), mod ? name.substring(0, name.indexOf('@')) : "");
            }
        }
    }

    private void read(Path jar, String archive) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (ZipEntry entry : Collections.list(zip.entries())) {
                if (entry.getName().endsWith(".class") && !entry.getName().startsWith("META-INF/")) {
                    byte[] bytes = zip.getInputStream(entry).readAllBytes();
                    String type = new ClassReader(bytes).getClassName();
                    if (classes.putIfAbsent(type, bytes) == null && !archive.isEmpty()) {
                        archives.put(type, archive);
                    }
                }
            }
        }
    }

    /** Null when the reference is met, else what is not there. */
    private String lacks(String member) {
        String owner = member.substring(0, member.indexOf('.'));
        if (owner.startsWith("[")) {
            return null;
        }
        if (shape(owner) == null) {
            return "the class " + owner;
        }
        return there(owner, member.substring(member.indexOf('.') + 1), 0) ? null : member;
    }

    private boolean there(String type, String member, int depth) {
        Shape shape = type == null || depth > 64 ? null : shape(type);
        if (shape == null) {
            return false;
        }
        if (shape.members.contains(member) || there(shape.parent, member, depth + 1)) {
            return true;
        }
        for (String each : shape.interfaces) {
            if (there(each, member, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private Shape shape(String type) {
        if (shapes.containsKey(type)) {
            return shapes.get(type);
        }
        byte[] bytes = classes.get(type);
        if (bytes == null) {
            try (java.io.InputStream in = ClassLoader.getSystemResourceAsStream(type + ".class")) {
                bytes = in == null ? null : in.readAllBytes();
            } catch (IOException error) {
                bytes = null;
            }
        }
        Shape shape = bytes == null ? null : new Shape();
        shapes.put(type, shape);
        if (bytes != null) {
            ClassReader reader = new ClassReader(bytes);
            shape.parent = reader.getSuperName();
            shape.interfaces = reader.getInterfaces();
            reader.accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                    shape.members.add(name + " " + desc);
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] thrown) {
                    shape.members.add(name + desc);
                    return null;
                }
            }, ClassReader.SKIP_CODE);
        }
        return shape;
    }

    interface Told {
        void of(String place, String kind, String member);
    }

    /** Each reference of the class's code, in order: its method, what it does with it, and {@code owner.name desc}. */
    private static void each(byte[] bytes, Told told) {
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String method, String desc, String signature, String[] thrown) {
                String place = method + desc;
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String name, String type) {
                        boolean reads = opcode == Opcodes.GETFIELD || opcode == Opcodes.GETSTATIC;
                        told.of(place, reads ? "reads" : "writes", owner + "." + name + " " + type);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String name, String type, boolean itf) {
                        told.of(place, "calls", owner + "." + name + type);
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String type, Handle bootstrap, Object... given) {
                        for (Object each : given) {
                            if (each instanceof Handle && ((Handle) each).getTag() > Opcodes.H_PUTSTATIC) {
                                told.of(place, "calls", ((Handle) each).getOwner() + "." + ((Handle) each).getName() + ((Handle) each).getDesc());
                            }
                        }
                    }
                };
            }
        }, ClassReader.SKIP_FRAMES);
    }

    private static void between(Path before, Path after) throws IOException {
        ReferencesAudit one = new ReferencesAudit();
        ReferencesAudit two = new ReferencesAudit();
        one.run(before);
        two.run(after);
        int same = 0;
        int other = 0;
        Set<String> all = new TreeSet<>(one.archives.keySet());
        all.addAll(two.archives.keySet());
        for (String type : all) {
            List<String> was = new java.util.ArrayList<>();
            List<String> is = new java.util.ArrayList<>();
            if (one.classes.containsKey(type)) {
                each(one.classes.get(type), (place, kind, member) -> was.add(type + "." + place + " " + kind + " " + member));
            }
            if (two.classes.containsKey(type)) {
                each(two.classes.get(type), (place, kind, member) -> is.add(type + "." + place + " " + kind + " " + member));
            }
            if (was.size() != is.size()) {
                System.out.println(type + ": " + was.size() + " references before, " + is.size() + " after");
                other++;
                continue;
            }
            for (int i = 0; i < is.size(); i++) {
                if (was.get(i).equals(is.get(i))) {
                    same++;
                } else {
                    System.out.println(one.archives.get(type) + " " + was.get(i) + "\n    now " + is.get(i));
                    other++;
                }
            }
        }
        System.out.println(same + " references as before, " + other + " other");
    }
}
