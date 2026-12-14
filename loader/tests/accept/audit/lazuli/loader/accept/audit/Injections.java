package lazuli.loader.accept.audit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * How often each injector landed, read from the classes Mixin exported ({@code mixin.debug.export}):
 * an injector's handler is merged into its target as {@code <kind>$<unique id>$<mixin config>$<name>},
 * and each place it applied calls it. An injector a mod marks optional can match nothing in a jar-mod's
 * copy without an error; comparing these counts with a run without jar-mods finds it. A callback at a
 * method's exits that lands fewer times because the copy has fewer exits is not missing: when it runs
 * before each return of the copy's method, the copy is counted as covered ({@link #COVERED}).
 */
final class Injections {
    private static final Pattern HANDLER = Pattern.compile("([a-zA-Z]+)\\$z[a-z]{2}\\d{3}\\$(.+)");
    /** The count a handler gets when it runs before every return of each method that calls it. */
    static final int COVERED = Integer.MAX_VALUE;
    /** How far before a return the callback's call may be (a cancellable callback tests its info first). */
    private static final int REACH = 8;

    private Injections() {
    }

    /** {@code class kind$config$name} to the number of calls to that handler, for each handler declared. */
    static Map<String, Integer> count(Path exported) throws IOException {
        Map<String, Integer> counts = new TreeMap<>();
        if (!Files.isDirectory(exported)) {
            return counts;
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(exported)) {
            files = walk.filter(f -> f.toString().endsWith(".class")).sorted().toList();
        }
        for (Path file : files) {
            ClassNode node = new ClassNode();
            new ClassReader(Files.readAllBytes(file)).accept(node, ClassReader.SKIP_FRAMES);
            for (MethodNode method : node.methods) {
                String key = key(node.name, method.name);
                if (key != null) {
                    counts.merge(key, 0, Integer::sum);
                }
            }
            Map<String, Boolean> exits = new TreeMap<>();
            for (MethodNode method : node.methods) {
                for (AbstractInsnNode insn : method.instructions) {
                    if (insn instanceof MethodInsnNode call && call.owner.equals(node.name)) {
                        String key = key(node.name, call.name);
                        if (key != null) {
                            counts.merge(key, 1, Integer::sum);
                            exits.merge(key, beforeEachReturn(method, call.name), Boolean::logicalAnd);
                        }
                    }
                }
            }
            exits.forEach((key, all) -> {
                if (all && key.contains(" handler$")) {
                    counts.put(key + " exits", COVERED);
                }
            });
        }
        return counts;
    }

    /** Whether a call to {@code handler} comes shortly before every return of the method. */
    private static boolean beforeEachReturn(MethodNode method, String handler) {
        int sinceCall = Integer.MAX_VALUE;
        for (AbstractInsnNode insn : method.instructions) {
            if (insn.getOpcode() < 0) {
                continue;
            }
            sinceCall = insn instanceof MethodInsnNode call && call.name.equals(handler) ? 0
                    : sinceCall == Integer.MAX_VALUE ? sinceCall : sinceCall + 1;
            int op = insn.getOpcode();
            if (op >= org.objectweb.asm.Opcodes.IRETURN && op <= org.objectweb.asm.Opcodes.RETURN && sinceCall > REACH) {
                return false;
            }
        }
        return true;
    }

    /** The injectors that land fewer times with the jar-mods than without, as audit lines. */
    static List<String> silent(Map<String, Integer> base, Map<String, Integer> run) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : base.entrySet()) {
            if (entry.getKey().endsWith(" exits")) {
                continue;
            }
            Integer now = run.get(entry.getKey());
            if (now != null && now < entry.getValue() && run.get(entry.getKey() + " exits") == null) {
                out.add("part\tsilent\t" + entry.getKey().replace(' ', '\t') + "\tapplied " + now + " times, "
                        + entry.getValue() + " without jar-mods");
            }
        }
        return out;
    }

    private static String key(String owner, String name) {
        Matcher matcher = HANDLER.matcher(name);
        return matcher.matches() ? owner + " " + matcher.group(1) + "$" + matcher.group(2) : null;
    }
}
