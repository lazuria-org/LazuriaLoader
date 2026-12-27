import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * A client that really draws, run from a script on a display of its own, with its frames saved as PNG files:
 *
 * <pre>
 * java build/Build.java check
 * java -Xmx256m src/playtest/probes/accept/RenderedClient.java INSTANCE SCRIPT OUT [option=value...]
 * </pre>
 *
 * <p>The options are listed in {@code Rendered}, the script's commands in {@code EyeScript}. A crash, a closed
 * window, a game that stops drawing or a script that waits in vain fails the run and prints the stacks. Needs
 * {@code kwin_wayland}, {@code dbus-run-session}, a GPU and the launcher's LWJGL 2 ({@code LAZURIA_LWJGL}, default
 * Prism Launcher's downloads).
 *
 * <p>This single-file JDK 21 entry compiles {@code rendered/} into {@code target/loader/accept/rendered}.
 */
public final class RenderedClient {
    private RenderedClient() {
    }

    private static void compile(String release, List<String> files, Path deps, Path classes) {
        List<String> javac = new ArrayList<>(List.of("--release", release, "-encoding", "UTF-8", "-Xlint:all,-options",
                "-Werror", "-proc:none", "-cp", deps.resolve("asm-9.10.1.jar") + ":" + deps.resolve("lwjgl-2.9.3.jar"),
                "-d", classes.toString()));
        javac.addAll(files);
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the rendered client's runner does not compile");
        }
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath().normalize();
        Path sources = root.resolve("src/playtest/probes/accept/rendered");
        Path deps = root.resolve("local/loader-deps");
        if (!Files.isDirectory(sources) || !Files.isDirectory(deps)) {
            throw new IllegalStateException("run from the repository root, after Build.java fetch");
        }
        Path classes = root.resolve("target/loader/accept/rendered");
        List<String> runner = new ArrayList<>();
        List<String> eye = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(sources)) {
            walk.filter(p -> p.toString().endsWith(".java")).sorted().forEach(p -> (p.getParent().endsWith("eye") ? eye
                    : runner).add(p.toString()));
        }
        compile("21", runner, deps, classes);
        compile("8", eye, deps, classes); // the eye runs in the game, which may run on Java 8
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL(), deps.resolve(
                "asm-9.10.1.jar").toUri().toURL()}, RenderedClient.class.getClassLoader())) {
            loader.loadClass("lazuria.tests.accept.rendered.Rendered").getMethod("main", Path.class, Path.class,
                    String[].class).invoke(null, root, classes, args);
        }
    }
}
