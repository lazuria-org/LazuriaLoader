import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * The mixed StationAPI acceptance: a dedicated host with StationAPI and Stone Walls, a ModLoader and ModLoaderMP
 * mod and a Forge 1.0.7 jar-mod, and two headless guests with the same mods, all on Java 17 or later, checked on
 * what the guests see. A slow target (a few minutes), outside {@code Build.java check}:
 *
 * <pre>
 * java build/Build.java check
 * java src/playtest/probes/accept/StationHostAcceptance.java
 * </pre>
 *
 * <p>This single-file entry compiles the runner ({@code runner/} and {@code station/}) into
 * {@code target/loader/accept} and runs {@code lazuria.tests.accept.StationHost} in this JVM. Inputs are listed
 * in {@code AcceptInputs}, plus StationAPI's folder ({@code $LAZURIA_STATIONAPI}, else {@code local/stationapi},
 * as for {@code StationApiAudit.java}); the guests and the host run in this JVM's Java.
 */
public final class StationHostAcceptance {
    private StationHostAcceptance() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath().normalize();
        Path accept = root.resolve("src/playtest/probes/accept");
        if (!Files.isDirectory(accept.resolve("station"))) {
            throw new IllegalStateException("run from the repository root");
        }
        Path deps = Path.of(System.getenv().getOrDefault("LAZURIA_LOADER_DEPS", root.resolve("local/loader-deps")
                .toString()));
        // the null-GL generator of Build.java check (target/loader/classes/nullgl) completes the stand-ins
        List<Path> asm = List.of(deps.resolve("asm-9.10.1.jar"), deps.resolve("asm-tree-9.10.1.jar"),
                root.resolve("target/loader/classes/nullgl"));
        Path classes = root.resolve("target/loader/accept/station");
        List<String> javac = new ArrayList<>(List.of("--release", "21", "-encoding", "UTF-8", "-Xlint:all",
                "-Werror", "-proc:none", "-d", classes.toString(), "-cp", String.join(java.io.File.pathSeparator,
                asm.stream().map(Path::toString).toList())));
        for (String dir : List.of("runner", "station")) {
            try (Stream<Path> walk = Files.walk(accept.resolve(dir))) {
                walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(javac::add);
            }
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the acceptance runner does not compile");
        }
        List<URL> urls = new ArrayList<>(List.of(classes.toUri().toURL()));
        for (Path jar : asm) {
            urls.add(jar.toUri().toURL());
        }
        try (URLClassLoader loader = new URLClassLoader(urls.toArray(new URL[0]),
                StationHostAcceptance.class.getClassLoader())) {
            loader.loadClass("lazuria.tests.accept.StationHost").getMethod("main", Path.class, String[].class)
                    .invoke(null, root, args);
        } catch (java.lang.reflect.InvocationTargetException error) {
            System.err.println("stationapi host acceptance: FAILED");
            throw error.getCause() instanceof Exception ? (Exception) error.getCause() : error;
        }
    }
}
