package lazuria.tests.accept;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

/**
 * The pack the bridge plays an oracle case in: the 1.2.5 mods alone (the default), or those beside another pack, so a
 * case shows the 1.2.5 mods' behaviour holds in a combined game (a classic and a StationAPI pack with
 * {@code [mods.prefer] buildcraft = "1.2.5"}). Read from the environment:
 *
 * <ul>
 *   <li>{@code $ORACLE125_TAG}: the pack's name; its verdicts go to the ledger as {@code <case>@<tag>};
 *   <li>{@code $ORACLE125_BASE}: a game directory copied in first, but its worlds, logs and settings (a MultiMC
 *       instance's jarmods, mods and config, the files its libraries read);
 *   <li>{@code $ORACLE125_EXTRA_MODS}: more archives for {@code mods/}, space separated;
 *   <li>{@code $ORACLE125_TOML}: lines of {@code lazuria.toml} (a {@code \n} in it ends a line);
 *   <li>{@code $ORACLE125_CLASSPATH}: class path entries the pack's libraries need (StationAPI's);
 *   <li>{@code $ORACLE125_JAVA}: the home of the Java the pack needs (17 or later for StationAPI), else Java 8;
 *   <li>{@code $ORACLE125_SKIP}: the base's {@code mods/} archives left out, space separated (a client mod whose own
 *       bug would stop a case the 1.2.5 mods do not cause; the pack folder says why).
 * </ul>
 *
 * <p>Or {@code $ORACLE125_PACK}: a pack folder holding all of these ({@link #folder}). The host scenes
 * ({@link Bridge125Host}) lay the same pack on the host and the guest.
 */
final class OracleBase {
    final String tag;
    private final String base;
    private final String extraMods;
    private final String toml;
    private final String classPath;
    private final String java;
    private final String skip;
    /** How many numbers one mod of the pack takes from another as its players start it ({@code replaced}, else none). */
    final int replaced;

    private OracleBase(UnaryOperator<String> value) {
        tag = value.apply("ORACLE125_TAG");
        base = value.apply("ORACLE125_BASE");
        extraMods = value.apply("ORACLE125_EXTRA_MODS");
        toml = value.apply("ORACLE125_TOML");
        classPath = value.apply("ORACLE125_CLASSPATH");
        java = value.apply("ORACLE125_JAVA");
        skip = value.apply("ORACLE125_SKIP");
        String taken = value.apply("ORACLE125_REPLACED");
        replaced = taken.isEmpty() ? 0 : Integer.parseInt(taken);
    }

    /**
     * The pack the environment names: {@code $ORACLE125_PACK}, a pack folder ({@link #folder}), else the variables
     * above one by one.
     */
    static OracleBase fromEnvironment() throws IOException {
        String folder = AcceptInputs.env("ORACLE125_PACK", "");
        return folder.isEmpty() ? new OracleBase(name -> AcceptInputs.env(name, "")) : folder(Path.of(folder));
    }

    /**
     * A pack kept as a folder, so a combined run is played again the same way: {@code .minecraft} (the base),
     * {@code lazuria.toml}, and {@code pack.properties} with {@code tag}, {@code java} (a Java home),
     * {@code mods} (archives, space separated), {@code skip} (the base's {@code mods/} archives left out),
     * {@code replaced} (how many numbers its own mods take from one another) and
     * {@code classpath} (entries, colon separated; an entry ending in {@code /*.jar} is each archive of that folder,
     * in name order, but those whose name holds {@code classpath.skip}). A relative path is the folder's.
     */
    static OracleBase folder(Path dir) throws IOException {
        Properties pack = new Properties();
        try (Reader in = Files.newBufferedReader(dir.resolve("pack.properties"))) {
            pack.load(in);
        }
        List<String> entries = new ArrayList<>();
        String skip = pack.getProperty("classpath.skip", "");
        for (String entry : pack.getProperty("classpath", "").split(":")) {
            if (entry.endsWith("/*.jar")) {
                try (Stream<Path> jars = Files.list(dir.resolve(entry.substring(0, entry.length() - 6)))) {
                    jars.filter(j -> j.toString().endsWith(".jar") && (skip.isEmpty()
                            || !j.getFileName().toString().contains(skip))).sorted().forEach(j -> entries.add(j.toString()));
                }
            } else if (!entry.isBlank()) {
                entries.add(dir.resolve(entry).toString());
            }
        }
        Path toml = dir.resolve("lazuria.toml");
        String lines = Files.exists(toml) ? String.join("\\n", Files.readAllLines(toml)) : "";
        StringBuilder mods = new StringBuilder();
        for (String mod : pack.getProperty("mods", "").trim().split("\\s+")) {
            mods.append(mod.isEmpty() ? "" : dir.resolve(mod) + " ");
        }
        Map<String, String> values = Map.of("ORACLE125_TAG", pack.getProperty("tag",
                dir.getFileName().toString()), "ORACLE125_BASE", dir.resolve(".minecraft").toString(),
                "ORACLE125_EXTRA_MODS", mods.toString().trim(), "ORACLE125_TOML", lines,
                "ORACLE125_CLASSPATH", String.join(":", entries), "ORACLE125_JAVA", pack.getProperty("java", ""),
                "ORACLE125_SKIP", pack.getProperty("skip", ""), "ORACLE125_REPLACED", pack.getProperty("replaced", ""));
        return new OracleBase(values::get);
    }

    /** The case's name in the ledger and the runs folder. */
    String name(String name) {
        return tag.isEmpty() ? name : name + "@" + tag;
    }

    /**
     * The pack laid out under the bridge's game directory, before the 1.2.5 mods and the original's config. A pack
     * with a base plays in its game directory, as MultiMC starts an instance: mods that read a file by a relative
     * name (mod_PortalGun.properties) find the pack's own.
     */
    void lay(Peer client) throws IOException {
        if (!base.isEmpty()) { // the pack's game directory but what one play makes: worlds, logs, settings
            client.workDir = client.game;
            try (Stream<Path> top = Files.list(Path.of(base))) {
                for (Path from : top.toList()) {
                    String file = from.getFileName().toString();
                    if (!List.of("saves", "logs", "stats", ".lazuria", ".fabric", "lazuria.toml", "options.txt",
                            "server.properties", "console.txt").contains(file) && !file.endsWith(".log")
                            && !file.endsWith(".lck") && !file.startsWith("lazuria-")) {
                        if (Files.isDirectory(from)) {
                            OracleInputs.copyTree(from, client.game.resolve(file));
                        } else {
                            Files.createDirectories(client.game);
                            Files.copy(from, client.game.resolve(file));
                        }
                    }
                }
            }
        }
        Files.createDirectories(client.game.resolve("mods"));
        for (String left : skip.trim().isEmpty() ? new String[0] : skip.trim().split("\\s+")) {
            Files.deleteIfExists(client.game.resolve("mods").resolve(left));
        }
        for (String mod : extraMods.trim().isEmpty() ? new String[0] : extraMods.trim().split("\\s+")) {
            Path from = Path.of(mod);
            Files.copy(from, client.game.resolve("mods").resolve(from.getFileName()));
        }
        if (!toml.isEmpty()) {
            client.writeFile("lazuria.toml", toml.replace("\\n", "\n") + "\n");
        }
    }

    /**
     * The settings a pack's play starts with: {@code own}, and the keys of the options file {@code $ORACLE125_KEYS} names,
     * the pack's as its players get them. Without it each mod has its default keys, and two may share one.
     */
    String options(String own) throws IOException {
        String file = System.getenv("ORACLE125_KEYS");
        StringBuilder out = new StringBuilder(own);
        for (String line : file == null || tag.isEmpty() ? List.<String>of() : Files.readAllLines(Path.of(file))) {
            out.append(line.startsWith("key_") ? line + "\n" : "");
        }
        return out.toString();
    }

    /**
     * The original's configuration ({@code from}: its {@code config}, {@code buildcraft} and {@code redpower} folders) laid over the
     * game, so the 1.2.5 mods take the original's ids. A file of a mod the pack holds another copy of is the 1.2.5
     * copy's when the pack's {@code [mods.prefer]} plays that copy, and goes to {@code era125/}, the copy's own folder
     * beside another copy (rule {@code mods.copy-files}); it is left out when the pack plays another copy
     * ({@code buildcraft = "classic"}): the original's ids would clash with the pack's (BuildCraft's oil at 162,
     * JBDynamo's block). A file is a mod's when its name, or a folder's name (under {@code config/}, or the top one
     * otherwise), starts with the mod's id (letters and digits alone, any case).
     * With {@code $ORACLE125_FREE_IDS=on} nothing is laid: the mods number themselves in the pack, as a player's do.
     */
    void layConfig(Path from, Path game) throws IOException {
        List<String> others = new ArrayList<>();
        List<String> copies = new ArrayList<>();
        boolean prefer = false;
        for (String line : toml.split("\\\\n")) {
            String t = line.trim();
            prefer = t.startsWith("[") ? t.equals("[mods.prefer]") : prefer;
            if (prefer && t.contains("=")) {
                boolean era = t.substring(t.indexOf('=') + 1).trim().equals("\"1.2.5\"");
                (era ? copies : others).add(plain(t.substring(0, t.indexOf('='))));
            }
        }
        if (!Files.isDirectory(from) || "on".equals(System.getenv("ORACLE125_FREE_IDS"))) {
            return;
        }
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path p : walk.filter(Files::isRegularFile).toList()) {
                Path rel = from.relativize(p);
                boolean own = !tag.isEmpty() && rel.startsWith("redpower"); // its file stops the game on a taken number
                if (!own && !ofAny(rel, others)) {
                    Path to = game.resolve((ofAny(rel, copies) ? "era125/" : "") + rel);
                    Files.createDirectories(to.getParent());
                    Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static boolean ofAny(Path rel, List<String> mods) {
        boolean of = false;
        for (int i = rel.getName(0).toString().equals("config") ? 1 : 0; i < rel.getNameCount(); i++) {
            String name = plain(rel.getName(i).toString());
            of |= mods.stream().anyMatch(mod -> !mod.isEmpty() && name.startsWith(mod));
        }
        return of;
    }

    private static String plain(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /**
     * The bridge's JVM: Java 8 with the null GL, or the pack's Java with its libraries and the opens jar-mods need.
     * A pack's client mods use more of LWJGL than Beta does (Better Weather reads a texture back, Distant Horizons
     * makes double buffers), so the loader's whole null GL comes first, then the pack's libraries (its own LWJGL),
     * then the headless LWJGL's sound stand-ins.
     */
    Peer.Jvm jvm(AcceptInputs in) {
        if (java.isEmpty() && classPath.isEmpty()) {
            return in.java8();
        }
        List<Path> path = new ArrayList<>(List.of(in.loader.resolve("dist/lazuria-loader-nullgl-0.1.0.jar")));
        for (String entry : classPath.isEmpty() ? new String[0] : classPath.split(":")) {
            path.add(Path.of(entry));
        }
        path.addAll(in.java8().classPath());
        List<String> flags = java.isEmpty() ? List.of() : List.of("--add-opens", "java.base/java.net=ALL-UNNAMED",
                "--add-opens", "java.base/java.lang=ALL-UNNAMED", "--add-opens", "java.base/java.lang.invoke=ALL-UNNAMED",
                "--add-opens", "java.base/java.util=ALL-UNNAMED", "--add-exports",
                "java.base/sun.net.www.protocol.http=ALL-UNNAMED", "--add-exports",
                "java.base/sun.net.www.protocol.https=ALL-UNNAMED");
        Path binary = java.isEmpty() ? in.java8().java() : Path.of(java, "bin", "java");
        return new Peer.Jvm(binary, "-Xmx1536m", flags, path);
    }
}
