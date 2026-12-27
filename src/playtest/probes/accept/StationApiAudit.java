import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * The StationAPI audit: boots the game's class loading with StationAPI's mods and a set of jar-mods,
 * runs Mixin over every class StationAPI's mixins target, and lists each mixin, injector, accessor and
 * shadow that fails, with Mixin's own reason. Nothing is played; a run takes about a minute.
 *
 * <pre>
 * java build/Build.java check
 * java src/playtest/probes/accept/StationApiAudit.java [JARMODS_DIR [JARMODS_LIST]]
 * </pre>
 *
 * <p>This single-file JDK 21 entry compiles the runner ({@code audit/}) into {@code target/loader/accept}
 * and runs {@code lazuria.tests.accept.audit.AuditRun}. Inputs and the exit status are described there.
 */
public final class StationApiAudit {
    private StationApiAudit() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath().normalize();
        Path sources = root.resolve("src/playtest/probes/accept/audit");
        if (!Files.isDirectory(sources)) {
            throw new IllegalStateException("run from the repository root");
        }
        Path deps = Path.of(System.getenv().getOrDefault("LAZURIA_LOADER_DEPS", root.resolve("local/loader-deps")
                .toString()));
        List<Path> classPath = new ArrayList<>();
        for (String jar : List.of("asm-9.10.1.jar", "asm-tree-9.10.1.jar", "sponge-mixin-0.17.3+mixin.0.8.7.jar",
                "fabric-loader-0.19.3.jar")) {
            classPath.add(deps.resolve(jar));
        }
        Path classes = root.resolve("target/loader/accept/audit");
        List<String> javac = new ArrayList<>(List.of("--release", "17", "-encoding", "UTF-8", "-Xlint:all",
                "-Werror", "-proc:none", "-d", classes.toString(), "-cp", String.join(java.io.File.pathSeparator,
                classPath.stream().map(Path::toString).toList())));
        try (Stream<Path> walk = Files.walk(sources)) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(javac::add);
        }
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the audit runner does not compile");
        }
        List<URL> urls = new ArrayList<>(List.of(classes.toUri().toURL()));
        for (Path jar : classPath) {
            urls.add(jar.toUri().toURL());
        }
        try (URLClassLoader loader = new URLClassLoader(urls.toArray(new URL[0]),
                StationApiAudit.class.getClassLoader())) {
            int failing = (int) loader.loadClass("lazuria.tests.accept.audit.AuditRun").getMethod("main", Path.class,
                    String[].class).invoke(null, root, args);
            System.exit(failing == 0 ? 0 : 1);
        } catch (java.lang.reflect.InvocationTargetException error) {
            System.err.println("stationapi audit: did not run");
            throw error.getCause() instanceof Exception ? (Exception) error.getCause() : error;
        }
    }
}
