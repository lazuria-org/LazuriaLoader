package lazuli.loader.adapter.jarmod;

import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.TreeMap;
import lazuli.loader.core.discovery.ArchiveFile;
import lazuli.loader.spi.Archive;

/**
 * MultiMC's jar-mod order (last wins) and the jar-mod agent's single {@code mods/} copy rule: the
 * agent defines the {@code mods/} copy, the class path still serves the merged copy.
 */
public final class PrecedenceTests {
    private PrecedenceTests() {
    }

    private static Archive archive(String name, Archive.Origin origin, String... classes) {
        TreeMap<String, byte[]> entries = new TreeMap<>();
        for (String c : classes) {
            entries.put(c + ".class", (name + ":" + c).getBytes(StandardCharsets.UTF_8));
        }
        return new ArchiveFile(name, Paths.get(name), name, origin, 0, entries);
    }

    private static String winner(ClassPrecedence precedence, String c) {
        return new String(precedence.winners.get(c + ".class").bytes, StandardCharsets.UTF_8);
    }

    public static void testLastJarModWinsAndOneModsCopyBeatsIt() throws Exception {
        Archive first = archive("first.zip", Archive.Origin.JARMODS, "x", "y", "z", "w");
        Archive second = archive("second.zip", Archive.Origin.JARMODS, "x", "y", "w");
        Archive modA = archive("a.zip", Archive.Origin.MODS, "y", "z", "v", "u");
        Archive modB = archive("b.zip", Archive.Origin.MODS, "z", "u");
        ClassPrecedence p = new ClassPrecedence(Arrays.asList(first, second), Arrays.asList(modA, modB),
                n -> n.equals("w") || n.equals("v"));
        check(winner(p, "x").equals("second.zip:x"), "last jar-mod wins");
        check(winner(p, "y").equals("second.zip:y"), "the merged copy stays the resource");
        check(new String(p.definitions.get("y.class").bytes, StandardCharsets.UTF_8).equals("a.zip:y"),
                "a single mods/ copy is what gets defined");
        check(p.definitions.keySet().equals(Collections.singleton("y.class")), "definitions " + p.definitions.keySet());
        check(winner(p, "z").equals("second.zip:z") || winner(p, "z").equals("first.zip:z"), "two mods/ copies keep the jar");
        check(winner(p, "w").equals("second.zip:w"), "game class from the last jar-mod");
        check(winner(p, "v").equals("a.zip:v"), "a single mods/ copy of a game class beats the game");
        check(p.ambiguous.equals(Collections.singletonList("u.class a.zip b.zip")), "ambiguous " + p.ambiguous);
    }

    /** MultiMC writes the last jar-mod's entries first, each archive in its stored order. */
    public static void testMergeOrderFollowsMultiMc() throws Exception {
        TreeMap<String, byte[]> one = new TreeMap<>();
        TreeMap<String, byte[]> two = new TreeMap<>();
        for (String c : new String[] {"mod_B", "mod_A", "x"}) {
            one.put(c + ".class", new byte[0]);
        }
        for (String c : new String[] {"mod_C", "x"}) {
            two.put(c + ".class", new byte[0]);
        }
        Archive first = new ArchiveFile("first.zip", Paths.get("first.zip"), "1", Archive.Origin.JARMODS, 0, one, null,
                Arrays.asList("mod_B.class", "mod_A.class", "x.class"));
        Archive second = new ArchiveFile("second.zip", Paths.get("second.zip"), "2", Archive.Origin.JARMODS, 1, two,
                null, Arrays.asList("x.class", "mod_C.class"));
        lazuli.loader.core.mapping.RuntimeMappings same = new lazuli.loader.core.mapping.RuntimeMappings(
                "clientOfficial", "clientOfficial", n -> null, java.nio.file.Files.createTempDirectory("lazuli-order"));
        check(JarModAdapter.mergeOrder(Arrays.asList(first, second), same).equals(Arrays.asList("x.class",
                "mod_C.class", "mod_B.class", "mod_A.class")), "order " + JarModAdapter.mergeOrder(
                Arrays.asList(first, second), same));
        check(first.entryOrder().get(0).equals("mod_B.class") && first.entries().get(0).equals("mod_A.class"),
                "stored order and name order");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
