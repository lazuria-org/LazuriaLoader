package lazuria.mods.jarmod;

import java.nio.charset.StandardCharsets;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.TreeMap;
import lazuria.core.discovery.ArchiveFile;
import lazuria.api.Archive;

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

    /** A mod in mods/ finds the jar-mods' classes in the game's archive, and its own in its own. */
    public static void testAModFindsTheJarModsInTheGame() throws Exception {
        java.net.URL game = Paths.get("lazuria-jarmods.jar").toUri().toURL();
        String jarMod = PrecedenceTests.class.getName().replace('.', '/');
        JarModSource.locate(game, Collections.singleton(jarMod));
        try {
            check(JarModSource.seenFromMods(PrecedenceTests.class).getCodeSource().getLocation().equals(game),
                    "a jar-mod's class lies outside the game");
            check(JarModSource.seenFromMods(ArchiveFile.class) == ArchiveFile.class.getProtectionDomain(),
                    "a mod's own class moved");
        } finally {
            JarModSource.locate(null, Collections.<String>emptySet());
        }
    }

    /** A file of the game a jar-mod replaced is read from the jar-mod, as in the merged JAR; others stay. */
    public static void testAFileAJarModReplacedIsItsCopy() throws Exception {
        java.nio.file.Path folder = java.nio.file.Files.createTempDirectory("jar-mod-files");
        java.nio.file.Files.createDirectories(folder.resolve("game/lang"));
        java.nio.file.Files.write(folder.resolve("game/lang/en.lang"), new byte[] {1});
        java.nio.file.Files.write(folder.resolve("game/same.png"), new byte[] {3});
        java.nio.file.Path jar = folder.resolve("jarmods.jar");
        try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("lang/en.lang"));
            zip.write(2);
        }
        TreeMap<String, byte[]> added = new TreeMap<>();
        added.put("lang/en.lang", new byte[] {2});
        added.put("same.png", new byte[] {3});
        added.put("mod.png", new byte[] {4});
        try (java.net.URLClassLoader game = new java.net.URLClassLoader(new java.net.URL[] {
            folder.resolve("game").toUri().toURL()}, null)) {
            java.util.Map<String, java.net.URL> files = JarModResources.differing(added, game, jar.toUri().toURL());
            check(files.keySet().equals(Collections.singleton("lang/en.lang")), "replaced " + files.keySet());
            JarModResources.replace(files);
            try (java.io.InputStream in = JarModResources.stream(PrecedenceTests.class, "/lang/en.lang")) {
                check(in != null && in.read() == 2, "the game's copy was read");
            }
            check(JarModResources.stream(PrecedenceTests.class, "/absent") == null, "a file nobody has");
        } finally {
            JarModResources.replace(new TreeMap<>());
        }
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
        lazuria.core.mapping.RuntimeMappings same = new lazuria.core.mapping.RuntimeMappings(
                "clientOfficial", "clientOfficial", n -> null, java.nio.file.Files.createTempDirectory("lazuria-order"));
        check(JarModAdapter.mergeOrder(Arrays.asList(first, second), same).equals(Arrays.asList("x.class",
                "mod_C.class", "mod_B.class", "mod_A.class")), "order " + JarModAdapter.mergeOrder(
                Arrays.asList(first, second), same));
        check(first.entryOrder().get(0).equals("mod_B.class") && first.entries().get(0).equals("mod_A.class"),
                "stored order and name order");
    }

    public static void testAPlainModsScreenIsClassicToo() throws Exception {
        lazuria.core.mapping.RuntimeMappings same = new lazuria.core.mapping.RuntimeMappings(
                "clientOfficial", "clientOfficial", n -> null, java.nio.file.Files.createTempDirectory("screens"));
        java.util.Set<String> all = new java.util.HashSet<>();
        java.util.Set<String> classic = new java.util.HashSet<>(Collections.singleton("JarScreen"));
        JarModAdapter.indexMod(archive("mod.zip", Archive.Origin.MODS, "ui/Panel", "da"), "modloader",
                same, "da"::equals, all, classic);
        JarModAdapter.indexMod(archive("other.zip", Archive.Origin.MODS, "Later"), "bridge-1.2.5",
                same, n -> false, all, classic);
        check(classic.equals(new java.util.HashSet<>(Arrays.asList("JarScreen", "ui/Panel"))), classic.toString());
        check(all.contains("da") && all.contains("Later"), all.toString());
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
