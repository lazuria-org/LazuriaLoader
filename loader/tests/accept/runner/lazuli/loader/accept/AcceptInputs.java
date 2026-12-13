package lazuli.loader.accept;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * What the acceptance runs on, all outside git and checked before anything starts (fail closed):
 *
 * <ul>
 *   <li>the loader build of {@code java loader/build/Build.java check} in {@code target/loader};
 *   <li>the pinned dependencies ({@code $LAZULI_LOADER_DEPS}, else {@code local/loader-deps}), asm-util
 *       included ({@code Build.java fetch});
 *   <li>the official client JAR ({@code $LAZULI_GAME_JARS}, else {@code local/game});
 *   <li>a Java 8 runtime for the game: {@code $LAZULI_JAVA8}, a JDK or JRE home (the StationAPI acceptance runs
 *       in this JVM instead);
 *   <li>a null-GL LWJGL for windowless clients: {@code $LAZULI_HEADLESS_LWJGL}, a class path (Worldline's
 *       {@code local/twins/headless/lwjgl} and {@code extra});
 *   <li>the player's own jar-mods, found by SHA-256 in {@code $LAZULI_JARMODS}: ModLoader B1.7.3, ModLoaderMp
 *       1.7.3 Unofficial v2 and Minecraft Forge 1.0.7 (client). They are never committed.
 * </ul>
 */
final class AcceptInputs {
    static final Map<String, String> JAR_MODS = new LinkedHashMap<>();

    static {
        // MultiMC's order of the classic stack: ModLoaderMp, then ModLoader (whose copies win), then Forge
        JAR_MODS.put("mlmp", "69dc20ce6cb578e0101471ea9a4e270a45f7f771cc46fcbab993bef7e9da4e23");
        JAR_MODS.put("modloader", "78bc1107a2ae78334d1086c7f372601c141b53345f23ce73931ef318df5cf83e");
        JAR_MODS.put("forge", "4593856b151f2ee342d0a072762d081b029021f3c503e75af1159ac787298d4e");
    }

    final Path root;
    final Path loader;
    final Path deps;
    final Path client;
    final Path java8;
    final List<Path> headless = new ArrayList<>();
    final Map<String, Path> jarMods = new LinkedHashMap<>();

    AcceptInputs(Path root) throws IOException {
        this.root = root;
        loader = root.resolve("target/loader");
        for (String built : List.of("dist/lazuli-loader-b1.7.3-client-0.1.0.jar", "dist/lazuli-loader-launch-0.1.0.jar",
                "game/client-named.jar", "classes/core", "classes/spi", "classes/launch")) {
            require(loader.resolve(built), "run: java loader/build/Build.java check");
        }
        deps = Path.of(env("LAZULI_LOADER_DEPS", root.resolve("local/loader-deps").toString()));
        for (String jar : List.of("asm-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-commons-9.10.1.jar",
                "asm-analysis-9.10.1.jar", "asm-util-9.10.1.jar", "fabric-loader-0.19.3.jar",
                "sponge-mixin-0.17.3+mixin.0.8.7.jar", "calamus-intermediary-gen2-b1.7.3-v2.jar",
                "feather-gen2-b1.7.3+build.1-v2.jar")) {
            require(deps.resolve(jar), "run: java loader/build/Build.java fetch");
        }
        client = Path.of(env("LAZULI_GAME_JARS", root.resolve("local/game").toString()))
                .resolve("minecraft-b1.7.3-client.jar");
        require(client, "set LAZULI_GAME_JARS to the folder of the official JARs");
        String home = env("LAZULI_JAVA8", "");
        java8 = Path.of(home, "bin", "java");
        for (String entry : env("LAZULI_HEADLESS_LWJGL", "").split(java.io.File.pathSeparator)) {
            if (!entry.isEmpty()) {
                headless.add(require(Path.of(entry), "set LAZULI_HEADLESS_LWJGL to the null-GL LWJGL class path"));
            }
        }
        if (headless.isEmpty()) {
            throw new IllegalStateException("set LAZULI_HEADLESS_LWJGL to the null-GL LWJGL class path");
        }
        Path folder = require(Path.of(env("LAZULI_JARMODS", root.resolve("local/jarmods").toString())),
                "set LAZULI_JARMODS to a folder holding ModLoader, ModLoaderMp and Forge 1.0.7");
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                String sha = sha256(file);
                JAR_MODS.forEach((name, pinned) -> {
                    if (pinned.equals(sha)) {
                        jarMods.put(name, file);
                    }
                });
            }
        }
        for (String name : JAR_MODS.keySet()) {
            if (!jarMods.containsKey(name)) {
                throw new IllegalStateException(folder + " holds no " + name + " archive with SHA-256 " + JAR_MODS.get(name));
            }
        }
    }

    /** The JVM of the classic acceptance: Java 8 with the null-GL LWJGL. */
    Peer.Jvm java8() {
        return new Peer.Jvm(require(java8, "set LAZULI_JAVA8 to a Java 8 home"), "-Xmx1g", List.of(), headless);
    }

    Path dep(String jar) {
        return deps.resolve(jar);
    }

    static Path require(Path path, String hint) {
        if (!Files.exists(path)) {
            throw new IllegalStateException("missing " + path + " (" + hint + ")");
        }
        return path;
    }

    static String sha256(Path file) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isEmpty() ? fallback : value;
    }
}
