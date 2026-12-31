package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** Command-line installer for Lazuria Loader (Prism/MultiMC zip, host jar, vanilla client, and server). */
public final class InstallerCli {
    private InstallerCli() {
    }

    public static void main(String[] arguments) {
        try {
            run(arguments);
        } catch (Exception error) {
            System.err.println("lazuria-loader-installer: " + error.getMessage());
            System.exit(1);
        }
    }

    static void run(String[] arguments) throws IOException {
        if (arguments.length == 0 || "--help".equals(arguments[0]) || "-h".equals(arguments[0])) {
            printUsage();
            return;
        }
        String mode = arguments[0];
        validate(arguments);
        Path repoRoot = findRepoRoot();
        DepsManifest deps = DepsManifest.load(repoRoot);

        if ("prism".equals(mode) || "host".equals(mode)) {
            boolean host = "host".equals(mode);
            Path out = optionPath(arguments, "--out", Paths.get(host ? "server.jar"
                    : "lazuria-loader-b1.7.3-prism-0.1.0.zip")).toAbsolutePath().normalize();
            Path packDir = optionalPath(arguments, "--pack");
            Path libs = optionalPath(arguments, "--libs");
            String name = optionalString(arguments, "--name");
            PackInstance pack = packDir == null ? null : new PackInstance(packDir.toAbsolutePath().normalize(),
                    libs != null ? libs.toAbsolutePath().normalize() : null,
                    name != null ? name : "Lazuria Loader pack (Beta 1.7.3)",
                    optionalString(arguments, "--java-args") == null ? "" : optionalString(arguments, "--java-args"),
                    java(optionalString(arguments, "--java")));
            if (host) {
                Path only = optionalPath(arguments, "--server-files");
                HostPackager.write(deps, out, pack, only == null ? null : only.toAbsolutePath().normalize());
                System.out.println("Wrote host: " + out + " (start it with java -jar)");
            } else {
                PrismPackager.packageInstance(deps, out, pack);
                System.out.println("Wrote Prism/MultiMC instance zip: " + out);
            }
            return;
        }
        if ("client".equals(mode)) {
            Path mcDir = optionPath(arguments, "--mc-dir", Paths.get("."));
            Path profile = VanillaClientInstaller.install(deps, mcDir.toAbsolutePath().normalize());
            System.out.println("Installed vanilla client profile: " + profile);
            return;
        }
        if ("server".equals(mode)) {
            Path targetDir = optionPath(arguments, "--dir", Paths.get("lazuria-server"));
            Path serverJar = optionalPath(arguments, "--server-jar");
            Path extraDeps = optionalPath(arguments, "--deps-dir");
            boolean allowFetch = hasFlag(arguments, "--fetch");
            List<Path> searchDirs = collectDepDirs(repoRoot, extraDeps);
            Path launch = ServerInstaller.install(
                    deps,
                    targetDir.toAbsolutePath().normalize(),
                    serverJar != null ? serverJar.toAbsolutePath().normalize() : null,
                    searchDirs,
                    allowFetch);
            System.out.println("Installed Lazuria server directory at " + targetDir.toAbsolutePath().normalize()
                    + " (launch script: " + launch + ")");
            return;
        }
        throw new IllegalArgumentException("unknown mode '" + mode + "' (expected prism, host, client, or server)");
    }

    /** A misspelt --pack or a missing directory must never turn into a different installation. */
    private static void validate(String[] args) {
        List<String> options;
        switch (args[0]) {
            case "prism":
                options = java.util.Arrays.asList("--out", "--pack", "--libs", "--name", "--java-args", "--java");
                break;
            case "host":
                options = java.util.Arrays.asList("--out", "--pack", "--libs", "--name", "--server-files", "--java");
                break;
            case "client":
                options = java.util.Collections.singletonList("--mc-dir");
                break;
            case "server":
                options = java.util.Arrays.asList("--dir", "--server-jar", "--deps-dir", "--fetch");
                break;
            default:
                throw new IllegalArgumentException("unknown mode '" + args[0] + "'. Choose prism, host, client or server.");
        }
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 1; i < args.length; i++) {
            String option = args[i];
            if (!options.contains(option) || !seen.add(option)) {
                throw new IllegalArgumentException("Unknown or repeated option " + option + ". See --help.");
            }
            if (!option.equals("--fetch") && (++i == args.length || args[i].startsWith("--") && !option.equals("--java-args")
                    || args[i].trim().isEmpty())) {
                throw new IllegalArgumentException("Supply a value after " + option + ".");
            }
        }
        if (seen.size() > (seen.contains("--out") ? 1 : 0) && !seen.contains("--pack") && !args[0].equals("client")
                && !args[0].equals("server")) {
            throw new IllegalArgumentException("Supply --pack with --libs, --name, --java, --java-args or --server-files.");
        }
    }

    /** The oldest Java a pack says its mods run on. */
    private static int java(String least) {
        if (least == null) {
            return PackInstance.JAVA_MAJOR;
        }
        if (!least.matches("[0-9]{1,2}") || Integer.parseInt(least) < PackInstance.OLDEST) {
            throw new IllegalArgumentException("Supply " + PackInstance.OLDEST + " or a newer Java after --java.");
        }
        return Integer.parseInt(least);
    }

    private static List<Path> collectDepDirs(Path repoRoot, Path extraDeps) {
        List<Path> dirs = new ArrayList<Path>();
        if (extraDeps != null) {
            dirs.add(extraDeps.toAbsolutePath().normalize());
        }
        String envDeps = System.getenv("LAZURIA_LOADER_DEPS");
        if (envDeps != null && !envDeps.trim().isEmpty()) {
            dirs.add(Paths.get(envDeps));
        }
        if (repoRoot != null) {
            dirs.add(repoRoot.resolve("local/loader-deps"));
        }
        return dirs;
    }

    private static Path findRepoRoot() {
        Path current = Paths.get("").toAbsolutePath().normalize();
        if (Files.isRegularFile(current.resolve("build/deps.properties"))) {
            return current;
        }
        return null;
    }

    private static Path optionPath(String[] args, String flag, Path fallback) {
        Path p = optionalPath(args, flag);
        return p != null ? p : fallback;
    }

    private static Path optionalPath(String[] args, String flag) {
        String value = optionalString(args, flag);
        return value != null ? Paths.get(value) : null;
    }

    private static String optionalString(String[] args, String flag) {
        for (int i = 1; i + 1 < args.length; i++) {
            if (flag.equals(args[i])) {
                return args[i + 1];
            }
        }
        return null;
    }

    private static boolean hasFlag(String[] args, String flag) {
        for (int i = 1; i < args.length; i++) {
            if (flag.equals(args[i])) {
                return true;
            }
        }
        return false;
    }

    private static void printUsage() {
        System.out.println("Lazuria Loader Installer " + DepsManifest.LOADER_VERSION + " (Beta 1.7.3)");
        System.out.println("Unofficial project. Neither Mojang nor Microsoft approves or endorses Lazuria.");
        System.out.println("Usage:");
        System.out.println("  prism  --out <file.zip> [--pack <gameDir> [--libs <dir>] [--name <name>] [--java-args <options>] [--java 8]]");
        System.out.println("  host   --out <file.jar> [--pack <gameDir> [--libs <dir>] [--name <name>] [--server-files <dir>] [--java 8]]");
        System.out.println("  client --mc-dir <minecraftDir>");
        System.out.println("  server --dir <serverDir> [--server-jar <minecraft_server.jar>] "
                + "[--deps-dir <dir>] [--fetch]");
    }
}
