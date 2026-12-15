package lazuli.loader.accept;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * The pack the bridge plays an oracle case in: the 1.2.5 mods alone (the default), or those beside another pack, so a
 * case shows the 1.2.5 mods' behaviour holds in a combined game (Combo City's MangoPack and Pitstop Pack with
 * {@code [mods.prefer] buildcraft = "1.2.5"}). Read from the environment:
 *
 * <ul>
 *   <li>{@code $ORACLE125_TAG}: the pack's name; its verdicts go to the ledger as {@code <case>@<tag>};
 *   <li>{@code $ORACLE125_BASE}: a game directory copied in first, but its worlds, logs and settings (a MultiMC
 *       instance's jarmods, mods and config, the files its libraries read);
 *   <li>{@code $ORACLE125_EXTRA_MODS}: more archives for {@code mods/}, space separated;
 *   <li>{@code $ORACLE125_TOML}: lines of {@code lazuria.toml} (a {@code \n} in it ends a line);
 *   <li>{@code $ORACLE125_CLASSPATH}: class path entries the pack's libraries need (StationAPI's);
 *   <li>{@code $ORACLE125_JAVA}: the home of the Java the pack needs (17 or later for StationAPI), else Java 8.
 * </ul>
 */
final class OracleBase {
    final String tag;
    private final String base;
    private final String extraMods;
    private final String toml;
    private final String classPath;
    private final String java;

    private OracleBase() {
        tag = AcceptInputs.env("ORACLE125_TAG", "");
        base = AcceptInputs.env("ORACLE125_BASE", "");
        extraMods = AcceptInputs.env("ORACLE125_EXTRA_MODS", "");
        toml = AcceptInputs.env("ORACLE125_TOML", "");
        classPath = AcceptInputs.env("ORACLE125_CLASSPATH", "");
        java = AcceptInputs.env("ORACLE125_JAVA", "");
    }

    static OracleBase fromEnvironment() {
        return new OracleBase();
    }

    /** The case's name in the ledger and the runs folder. */
    String name(String name) {
        return tag.isEmpty() ? name : name + "@" + tag;
    }

    /** The pack laid out under the bridge's game directory, before the 1.2.5 mods and the original's config. */
    void lay(Peer client) throws IOException {
        if (!base.isEmpty()) { // the pack's game directory but what one play makes: worlds, logs, settings
            try (java.util.stream.Stream<Path> top = Files.list(Path.of(base))) {
                for (Path from : top.toList()) {
                    String file = from.getFileName().toString();
                    if (!List.of("saves", "logs", "stats", ".lazuli", ".fabric", "lazuria.toml", "options.txt",
                            "server.properties", "console.txt").contains(file) && !file.endsWith(".log")
                            && !file.endsWith(".lck") && !file.startsWith("lazuli-")) {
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
        for (String mod : extraMods.trim().isEmpty() ? new String[0] : extraMods.trim().split("\\s+")) {
            Path from = Path.of(mod);
            Files.copy(from, client.game.resolve("mods").resolve(from.getFileName()));
        }
        if (!toml.isEmpty()) {
            client.writeFile("lazuria.toml", toml.replace("\\n", "\n") + "\n");
        }
    }

    /** The bridge's JVM: Java 8 with the null GL, or the pack's Java with its libraries and the opens jar-mods need. */
    Peer.Jvm jvm(AcceptInputs in) {
        if (java.isEmpty() && classPath.isEmpty()) {
            return in.java8();
        }
        List<Path> path = new ArrayList<>(in.java8().classPath());
        for (String entry : classPath.isEmpty() ? new String[0] : classPath.split(":")) {
            path.add(Path.of(entry));
        }
        List<String> flags = java.isEmpty() ? List.of() : List.of("--add-opens", "java.base/java.net=ALL-UNNAMED",
                "--add-opens", "java.base/java.lang=ALL-UNNAMED", "--add-opens", "java.base/java.lang.invoke=ALL-UNNAMED",
                "--add-opens", "java.base/java.util=ALL-UNNAMED", "--add-exports",
                "java.base/sun.net.www.protocol.http=ALL-UNNAMED");
        Path binary = java.isEmpty() ? in.java8().java() : Path.of(java, "bin", "java");
        return new Peer.Jvm(binary, "-Xmx1536m", flags, path);
    }
}
