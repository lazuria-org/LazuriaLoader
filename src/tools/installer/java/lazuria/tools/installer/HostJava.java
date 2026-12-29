package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/** The Java a host runs on, and the window it is started from. */
final class HostJava {
    private HostJava() {
    }

    /** This Java when it is new enough, else one a launcher or an installer left on the computer. */
    static Path find() throws IOException {
        if (major(System.getProperty("java.version")) >= PackInstance.JAVA_MAJOR) {
            return program(Paths.get(System.getProperty("java.home")));
        }
        List<Path> roots = new ArrayList<Path>();
        String home = System.getProperty("user.home");
        for (String variable : new String[] {"APPDATA", "ProgramFiles", "JAVA_HOME"}) {
            String value = System.getenv(variable);
            if (value != null && !value.isEmpty()) {
                for (String under : "APPDATA".equals(variable) ? new String[] {"PrismLauncher/java",
                    ".minecraft/runtime"} : "ProgramFiles".equals(variable) ? new String[] {"Java", "Eclipse Adoptium",
                        "Microsoft", "Zulu"} : new String[] {""}) {
                    roots.add(Paths.get(value).resolve(under));
                }
            }
        }
        roots.addAll(Arrays.asList(Paths.get("/usr/lib/jvm"), Paths.get("/Library/Java/JavaVirtualMachines"),
                Paths.get(home, ".local/share/PrismLauncher/java"), Paths.get(home, ".sdkman/candidates/java")));
        for (Path root : roots) {
            Path found = javaUnder(root);
            if (found != null) {
                System.out.println("[host] Java: " + found);
                return found;
            }
        }
        throw new IOException("This host needs Java " + PackInstance.JAVA_MAJOR + " and was started with Java "
                + System.getProperty("java.version") + ". Install it from https://adoptium.net and start again.");
    }

    /** The program of a new enough Java at most four folders under {@code root}, by its {@code release} file. */
    static Path javaUnder(Path root) {
        if (!Files.isDirectory(root)) {
            return null;
        }
        try (java.util.stream.Stream<Path> walk = Files.walk(root, 4)) {
            for (Path release : (Iterable<Path>) walk.filter(p -> p.endsWith("release"))::iterator) {
                Properties told = new Properties();
                try (InputStream in = Files.newInputStream(release)) {
                    told.load(in);
                }
                Path java = program(release.getParent());
                if (major(told.getProperty("JAVA_VERSION", "0").replace("\"", "")) >= PackInstance.JAVA_MAJOR
                        && Files.isRegularFile(java)) {
                    return java;
                }
            }
        } catch (IOException | java.io.UncheckedIOException | IllegalArgumentException unreadable) {
            return null; // another user's folder: look on
        }
        return null;
    }

    static int major(String version) {
        String[] parts = version.split("[^0-9]+");
        int first = parts.length == 0 || parts[0].isEmpty() ? 0 : Integer.parseInt(parts[0]);
        return first == 1 && parts.length > 1 ? Integer.parseInt(parts[1]) : first;
    }

    private static Path program(Path javaHome) {
        return javaHome.resolve(windows() ? "bin/java.exe" : "bin/java");
    }

    static boolean windows() {
        return System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows");
    }

    /** A jar opened by a double click runs in javaw: a host nobody sees and nobody can stop. */
    static boolean openedWithNoConsole() {
        if (!windows() || System.console() != null) {
            return false;
        }
        try { // ProcessHandle, by name: this class loads on Java 8 too, to say which Java it needs
            Class<?> handle = Class.forName("java.lang.ProcessHandle");
            Object info = handle.getMethod("info").invoke(handle.getMethod("current").invoke(null));
            Object command = Class.forName("java.lang.ProcessHandle$Info").getMethod("command").invoke(info);
            return String.valueOf(command).toLowerCase(Locale.ROOT).contains("javaw.exe");
        } catch (ReflectiveOperationException java8) {
            return true;
        }
    }

    static void openConsole(Path jar) throws IOException {
        new ProcessBuilder("cmd", "/c", "start", "Lazuria host", program(Paths.get(System.getProperty("java.home")))
                .toString(), "-jar", jar.toString(), "--pause").start();
    }
}
