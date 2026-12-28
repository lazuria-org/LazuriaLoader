import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * What ends the game in the middle of play: a class of 1.2.5's own is loaded though Beta lacks part of what it uses, and
 * the game stops where that part would run ({@code Stops125}). This reads the classes a run translated and names each
 * such stop the mods can reach, with the way there: through what they call, and through every method of what they build,
 * since the game calls those. A stop that never runs in Beta stands with its reason in {@code stops125.tsv}; any other
 * fails.
 *
 * <pre>
 * java -cp local/loader-deps/asm-9.10.1.jar src/playtest/probes/accept/Stops125Audit.java GAME_DIR/.lazuria/derived
 * </pre>
 */
public final class Stops125Audit {
    /** The constants of 1.2.5's own: each is built as the game starts, and the log names those left out. */
    private static final String CONSTANTS = "Lazuria125Content$";
    private static final String STOP = "api/era/Vanilla";
    /** What the bridge builds of 1.2.5's AI for a mod's mob ({@code VanillaAi}): no mod names those tasks. */
    private static final String TASKS = "lazuria/bridge125/ai125/";

    private final Map<String, String> parents = new HashMap<>();
    private final Map<String, String> archives = new HashMap<>();
    /** The methods of each class, and for each {@code class.method} what it calls, builds and stops at. */
    private final Map<String, Set<String>> methods = new HashMap<>();
    private final Map<String, List<String[]>> calls = new HashMap<>();
    private final Map<String, Set<String>> stops = new HashMap<>();
    /** Each method reached, and the one it was reached from. */
    private final Map<String, String> from = new LinkedHashMap<>();
    private final Deque<String> open = new ArrayDeque<>();
    private final Set<String> built = new HashSet<>();

    private Stops125Audit() {
    }

    public static void main(String[] args) throws IOException {
        Map<String, String> known = new TreeMap<>();
        for (String line : Files.readAllLines(Path.of("src/playtest/resources/stops125.tsv"))) {
            if (!line.isBlank() && !line.startsWith("#")) {
                known.put(line.substring(0, line.indexOf('\t')), line.substring(line.indexOf('\t') + 1));
            }
        }
        Stops125Audit audit = new Stops125Audit();
        audit.read(Path.of(args[0]));
        audit.walk();
        int broken = 0;
        int all = 0;
        for (Map.Entry<String, Set<String>> stop : new TreeMap<>(audit.stops).entrySet()) {
            String type = stop.getKey().substring(0, stop.getKey().indexOf('.'));
            type = type.substring(type.lastIndexOf('/') + 1);
            all += stop.getValue().size();
            for (String why : stop.getValue()) {
                if (audit.from.containsKey(stop.getKey()) && !type.startsWith(CONSTANTS)
                        && !known.containsKey(type + " " + lacking(why)) && !known.containsKey(type + " *")) {
                    System.out.println(type + " " + lacking(why) + ": " + why + audit.way(stop.getKey()));
                    broken++;
                }
            }
        }
        System.out.println(audit.archives.size() + " classes, " + all + " places stop, " + known.size()
                + " with a reason, " + broken + " a mod can reach");
        System.exit(broken == 0 ? 0 : 1);
    }

    /** The member of 1.2.5 that Beta lacks, by which the list names a stop: the game's own names differ from run to run. */
    private static String lacking(String why) {
        Matcher member = Pattern.compile("1\\.2\\.5 (?:member|method) ([^, ]+)").matcher(why);
        return member.find() ? member.group(1) : "-";
    }

    private void read(Path derived) throws IOException {
        try (DirectoryStream<Path> archives = Files.newDirectoryStream(derived)) {
            for (Path archive : archives) {
                try (ZipFile zip = new ZipFile(archive.toFile())) {
                    for (ZipEntry entry : Collections.list(zip.entries())) {
                        if (entry.getName().endsWith(".class")) {
                            new ClassReader(zip.getInputStream(entry)).accept(new Reader(archive.getFileName().toString()), 0);
                        }
                    }
                } catch (ZipException other) {
                    // no archive: a note the loader keeps beside them
                }
            }
        }
    }

    /** From every method of the mods to what they reach among the classes of 1.2.5's own and the bridge's. */
    private void walk() {
        for (Map.Entry<String, Set<String>> type : methods.entrySet()) {
            String archive = archives.get(type.getKey());
            if (type.getKey().startsWith(TASKS) || !archive.contains("minecraft-1.2.5") && !archive.contains("bridge-1.2.5-api")) {
                type.getValue().forEach(m -> reach(type.getKey() + "." + m, ""));
                build(type.getKey(), "");
            }
        }
        while (!open.isEmpty()) {
            String method = open.poll();
            for (String[] call : calls.getOrDefault(method, List.of())) {
                if (call[1].startsWith("<init>")) {
                    build(call[0], method);
                }
                for (String type = call[0]; type != null; type = parents.get(type)) {
                    if (methods.getOrDefault(type, Set.of()).contains(call[1])) {
                        reach(type + "." + call[1], method);
                        break;
                    }
                }
            }
        }
    }

    /** What is built has each of its methods called, its parents' among them, but only the constructors named. */
    private void build(String type, String by) {
        for (String t = type; t != null && built.add(t); t = parents.get(t)) {
            for (String m : methods.getOrDefault(t, Set.of())) {
                if (!m.startsWith("<init>")) {
                    reach(t + "." + m, by);
                }
            }
        }
    }

    private void reach(String method, String by) {
        if (from.putIfAbsent(method, by) == null) {
            open.add(method);
        }
    }

    private String way(String method) {
        StringBuilder way = new StringBuilder();
        for (String m = from.get(method); m != null && !m.isEmpty(); m = from.get(m)) {
            way.append("\n    from ").append(m.replaceAll("\\(.*", ""));
        }
        return way.toString();
    }

    /** One class: its parent, and what each of its methods calls or stops at. */
    private final class Reader extends ClassVisitor {
        private final String archive;
        private String self;

        Reader(String archive) {
            super(Opcodes.ASM9);
            this.archive = archive;
        }

        @Override
        public void visit(int version, int access, String name, String sig, String superName, String[] itfs) {
            self = name;
            parents.put(name, superName);
            archives.put(name, archive);
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
            String method = self + "." + name + desc;
            methods.computeIfAbsent(self, t -> new HashSet<>()).add(name + desc);
            List<String[]> called = calls.computeIfAbsent(method, m -> new ArrayList<>());
            return new MethodVisitor(Opcodes.ASM9) {
                private Object text;

                @Override
                public void visitLdcInsn(Object value) {
                    text = value;
                }

                @Override
                public void visitMethodInsn(int opcode, String owner, String member, String memberDesc, boolean itf) {
                    if (member.equals("stop") && owner.endsWith(STOP)) {
                        stops.computeIfAbsent(method, m -> new TreeSet<>()).add(String.valueOf(text));
                    } else {
                        called.add(new String[] {owner, member + memberDesc});
                    }
                }
            };
        }
    }
}
