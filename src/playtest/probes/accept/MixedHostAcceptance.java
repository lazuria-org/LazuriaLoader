import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * The mixed-host acceptance: a dedicated host with a Fabric mod, a ModLoader and ModLoaderMP mod and a
 * Forge 1.0.7 jar-mod, and two headless guests with the same mods, checked on what the guests see. A slow
 * target (about two minutes), outside {@code Build.java check}:
 *
 * <pre>
 * java build/Build.java check
 * java src/playtest/probes/accept/MixedHostAcceptance.java
 * </pre>
 *
 * <p>With {@code -Daccept.layout=mods} each game folder has every mod in {@code mods/} and no {@code jarmods.list}.
 *
 * <p>{@code MixedHostAcceptance.java bridge125-solo [1.2.5 mods folder]} runs the 1.2.5 bridge's single-player
 * acceptance instead ({@code Bridge125Solo}); {@code bridge125-host <1.2.5 mods folder>} a host and a guest with
 * those 1.2.5 mods ({@code Bridge125Host}); {@code oracle125 <cases>} plays oracle cases on the original 1.2.5 game
 * and on the bridge and compares them ({@code Oracle125}); {@code guests125 <cases>} has a guest play them on a
 * dedicated host and compares both with the original ({@code Guests125}); {@code closed-world} a host whose world a mod closes
 * ({@code ClosedWorld}, half a minute); {@code port-taken} hosts that cannot listen ({@code PortTaken}).
 *
 * <p>This single-file JDK 21 entry compiles the runner ({@code runner/}) into {@code target/loader/accept}
 * and runs {@code lazuria.tests.accept.MixedHost} in this JVM. Inputs are listed in {@code AcceptInputs}.
 */
public final class MixedHostAcceptance {
    private MixedHostAcceptance() {
    }

    public static void main(String[] args) throws Exception {
        Path root = Path.of("").toAbsolutePath().normalize();
        Path sources = root.resolve("src/playtest/probes/accept/runner");
        if (!Files.isDirectory(sources)) {
            throw new IllegalStateException("run from the repository root");
        }
        Path classes = root.resolve("target/loader/accept/runner");
        List<String> files = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(sources)) {
            walk.filter(p -> p.toString().endsWith(".java")).map(Path::toString).sorted().forEach(files::add);
        }
        List<String> javac = new ArrayList<>(List.of("--release", "21", "-encoding", "UTF-8", "-Xlint:all",
                "-Werror", "-proc:none", "-d", classes.toString()));
        javac.addAll(files);
        if (ToolProvider.getSystemJavaCompiler().run(null, null, null, javac.toArray(new String[0])) != 0) {
            throw new IllegalStateException("the acceptance runner does not compile");
        }
        try (URLClassLoader loader = new URLClassLoader(new URL[] {classes.toUri().toURL()},
                MixedHostAcceptance.class.getClassLoader())) {
            String mode = args.length > 0 ? args[0] : "";
            boolean bridge = mode.equals("bridge125-solo") || mode.equals("bridge125-host")
                    || mode.equals("oracle125") || mode.equals("guests125");
            String main = mode.equals("bridge125-solo") ? "lazuria.tests.accept.Bridge125Solo"
                    : mode.equals("bridge125-host") ? "lazuria.tests.accept.Bridge125Host"
                    : mode.equals("closed-world") ? "lazuria.tests.accept.ClosedWorld"
                    : mode.equals("port-taken") ? "lazuria.tests.accept.PortTaken"
                    : mode.equals("guests125") ? "lazuria.tests.accept.Guests125"
                    : mode.equals("oracle125") ? "lazuria.tests.accept.Oracle125" : "lazuria.tests.accept.MixedHost";
            loader.loadClass(main).getMethod("main", Path.class, String[].class)
                    .invoke(null, root, bridge ? java.util.Arrays.copyOfRange(args, 1, args.length) : args);
        } catch (java.lang.reflect.InvocationTargetException error) {
            System.err.println("mixed host acceptance: FAILED");
            throw error.getCause() instanceof Exception ? (Exception) error.getCause() : error;
        }
    }
}
