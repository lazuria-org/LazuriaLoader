package lazuria.mods.bridge125;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lazuria.api.Mappings;
import lazuria.mods.bridge125.jar125.Game125;
import lazuria.mods.bridge125.translate.Era125Members;
import lazuria.mods.bridge125.translate.ModTranslation;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Each 1.2.5 member the bridge gives a helper ({@link Era125Members}) has it, with the very types the call takes. A
 * mod that reaches one whose helper has another type is refused by name; a class of 1.2.5's own is not, and ends the game
 * where it runs: a tamed dragon's task asked for the last mob its owner struck.
 */
public final class Era125RedirectTests {
    private static final Pattern TYPE = Pattern.compile("L([a-z]{1,3});");
    /** 1.2.5's own classes whose parent the helpers name; the others' is {@code Object}. */
    private static final Map<String, String> PARENTS = new HashMap<>();

    static {
        for (String kind : new String[] {"bk", "aaq", "fo", "cg"}) { // a mob's type, a use, a rarity, an armor's material
            PARENTS.put(kind, "java/lang/Enum");
        }
        PARENTS.put("ee", "abs");
        PARENTS.put("amc", "kw");
    }

    private Era125RedirectTests() {
    }

    public static void testEachRedirectHasItsHelper() throws Exception {
        Game125 jar = own();
        Set<String> methods = null;
        for (int opcode : new int[] {Opcodes.INVOKEVIRTUAL, Opcodes.INVOKESTATIC}) {
            methods = both(methods, lacking(opcode, jar, true));
        }
        Set<String> fields = null;
        for (int opcode : new int[] {Opcodes.GETFIELD, Opcodes.PUTFIELD, Opcodes.GETSTATIC, Opcodes.PUTSTATIC}) {
            fields = both(fields, lacking(opcode, jar, false));
        }
        methods.addAll(fields);
        if (!methods.isEmpty()) {
            throw new AssertionError("no helper of the types the call takes: " + methods);
        }
    }

    /** What lacks a helper as an object's member and as its class's: only one of the two is what 1.2.5 has. */
    private static Set<String> both(Set<String> before, Set<String> now) {
        if (before != null) {
            now.retainAll(before);
        }
        return now;
    }

    /** The members the bridge says it has no helper for, when a mod reaches each with this instruction. */
    private static Set<String> lacking(int opcode, Game125 jar, boolean method) throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, "Everything", null, "java/lang/Object", null);
        int count = 0;
        for (String key : new TreeSet<>(Era125Members.redirects())) {
            int dot = key.indexOf('.');
            int space = key.indexOf(' ');
            if (method == space > 0) {
                continue;
            }
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "m" + count++, "()V", null, null);
            m.visitCode();
            if (method) {
                int paren = key.indexOf('(');
                m.visitMethodInsn(opcode, key.substring(0, dot), key.substring(dot + 1, paren), key.substring(paren), false);
            } else {
                m.visitFieldInsn(opcode, key.substring(0, dot), key.substring(dot + 1, space), key.substring(space + 1));
            }
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(9, 0);
            m.visitEnd();
        }
        w.visitEnd();
        SortedMap<String, byte[]> classes = new TreeMap<>();
        classes.put("Everything.class", w.toByteArray());
        ModTranslation.Result result = ModTranslation.translate(classes, Collections.emptyMap(),
                Collections.singletonList("Everything"), Bridge125Tests.tiny(), "clientOfficial",
                Bridge125Tests.mappings("clientOfficial"), Bridge125Tests.game("clientOfficial")::get,
                Bridge125Tests.api("clientOfficial")::get, jar);
        Set<String> lacking = new TreeSet<>();
        for (String problem : result.problems) {
            Matcher found = Pattern.compile("uses the 1.2.5 member (.*), whose bridge ").matcher(problem);
            if (found.find()) {
                lacking.add(found.group(1));
            }
        }
        return lacking;
    }

    /** An empty class for each of 1.2.5's own that a redirect names, as the player's 1.2.5 archive has them. */
    private static Game125 own() throws Exception {
        Map<String, String> neutral = new HashMap<>();
        try (BufferedReader tiny = new BufferedReader(new InputStreamReader(Bridge125Tests.tiny(), StandardCharsets.UTF_8))) {
            for (String line = tiny.readLine(); line != null; line = tiny.readLine()) {
                String[] f = line.split("\t");
                if (f[0].equals("c") && f.length > 2) {
                    neutral.put(f[2], f[1]);
                }
            }
        }
        Mappings beta = Bridge125Tests.mappings("clientOfficial");
        Map<String, byte[]> game = Bridge125Tests.game("clientOfficial");
        Map<String, byte[]> jar = new TreeMap<>();
        for (String key : Era125Members.redirects()) {
            Matcher types = TYPE.matcher("L" + key.substring(0, key.indexOf('.')) + ";" + key);
            while (types.find()) {
                String name = types.group(1);
                if (neutral.containsKey(name) && !game.containsKey(beta.mapClass("intermediary", neutral.get(name)))) {
                    ClassWriter w = new ClassWriter(0);
                    w.visit(Opcodes.V1_6, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null,
                            PARENTS.getOrDefault(name, "java/lang/Object"), null);
                    w.visitEnd();
                    jar.put(name + ".class", w.toByteArray());
                }
            }
        }
        return Game125.of(jar);
    }
}
