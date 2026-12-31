package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.ServiceLoader;

/**
 * The one file a host is started with ({@code java -jar NAME.jar}, written by {@code host --out NAME.jar}): puts its pack
 * and its libraries into the host's folder, gets Minecraft Beta 1.7.3 from the player's launcher or once from Mojang, and
 * starts the game with no window as a dedicated host. A jar with no pack in it hosts the folder it is started in.
 */
public final class HostStarter {
    static final String PACK = "lazuria-installer/pack/";
    static final String EXTRA = "lazuria-installer/pack-libraries/";
    static final String LIST = "lazuria-installer/pack.list";
    static final String JAVA = "lazuria-installer/java.txt";
    static final String BUILD = "host-build.txt";
    private static final String BEFORE = "before-start.txt";
    private static final String UNFINISHED = BUILD + ".part";

    /** A distribution may supply initial files after parsing --dir and before opening any listener. */
    public interface Profile {
        void prepare(Path directory) throws IOException;
        default boolean command(String[] args) throws IOException { return false; }
        default boolean tools() { return false; }
    }

    public static void exportClient(Path input, Path output, String name) throws IOException {
        PrismPackager.packageInstance(DepsManifest.load(null), output, new PackInstance(input, null, name, "", 21));
    }

    private HostStarter() {
    }

    public static void main(String[] arguments) throws Exception {
        boolean pause = false;
        int code = 1;
        try {
            if (arguments.length > 0 && !arguments[0].startsWith("-")) {
                for (Profile profile : ServiceLoader.load(Profile.class, HostStarter.class.getClassLoader())) {
                    if (profile.command(arguments)) return;
                }
            }
            List<String> args = new ArrayList<String>(Arrays.asList(arguments));
            pause = args.remove("--pause");
            if (!pause && HostJava.openedWithNoConsole()) {
                HostJava.openConsole(self());
                return;
            }
            code = run(args);
        } catch (IOException | IllegalArgumentException error) {
            HostBanner.fail(error.getMessage());
        }
        if (pause) {
            HostBanner.say("Press Enter to close this window.");
            System.in.read();
        }
        System.exit(code);
    }

    private static int run(List<String> args) throws IOException, InterruptedException {
        String heap = "2g";
        Path dir = null;
        String name = "";
        boolean raw = args.remove("--raw");
        boolean installAcme = args.remove("--install-acme");
        boolean recover = args.remove("--recover-once");
        int least = least();
        for (int i = 0; i < args.size(); i += 2) {
            String value = i + 1 < args.size() ? args.get(i + 1) : null;
            if (value != null && "--dir".equals(args.get(i))) {
                dir = Paths.get(value);
            } else if (value != null && "--name".equals(args.get(i))) {
                name = value;
            } else if (value != null && "--java".equals(args.get(i)) && value.matches("[0-9]{1,2}")) {
                least = Integer.parseInt(value);
            } else if (value != null && "--heap".equals(args.get(i)) && value.matches("[0-9]+[mMgG]")) {
                heap = value;
            } else {
                throw new IllegalArgumentException("Usage: java -jar " + self().getFileName()
                        + " [--dir <folder>] [--heap <size, such as 2g>] [--raw] [--recover-once] [--install-acme]");
            }
        }
        List<String> pack = packFiles();
        HostBanner.open(pack.isEmpty() ? name : pack.get(0).replaceAll(" [0-9a-f]{12}$", ""));
        HostBanner.say("Unofficial project. Neither Mojang nor Microsoft approves or endorses Lazuria.");
        Path java = HostJava.find(least);
        if (dir == null) {
            dir = pack.isEmpty() ? Paths.get("") : self().resolveSibling(folderName(self().getFileName().toString()));
        }
        dir = dir.toAbsolutePath().normalize();
        HostBanner.say("Folder: " + dir);
        Files.createDirectories(dir);
        if (installAcme) {
            HostAcme.install(dir, true);
            return 0;
        }
        if (!pack.isEmpty()) {
            unpack(dir, pack);
        }
        for (Profile profile : ServiceLoader.load(Profile.class, HostStarter.class.getClassLoader())) profile.prepare(dir);
        settings(dir);
        try (HostBackups backups = new HostBackups(dir)) {
            HostTls.prepare(dir);
            return serve(dir, java, heap, raw, recover, backups);
        }
    }

    private static int serve(Path dir, Path java, String heap, boolean raw, boolean recover, HostBackups backups)
            throws IOException, InterruptedException {
        List<Path> classPath = HostLibraries.put(dir);
        while (true) {
            before(java, dir);
            int code = start(java, heap, raw, dir, classPath);
            if (code == 0 || code == 75) backups.snapshot();
            if (code == 75) {
                HostBanner.say("Restart requested. Players can reconnect after Done.");
            } else if (code != 0 && recover && code != 130 && code != 143) {
                recover = false;
                HostBanner.say("Unexpected exit. Retrying once in 5 seconds with the last saved world.");
                Thread.sleep(5000L);
            } else {
                return code;
            }
        }
    }

    /**
     * A pack's own programs that prepare its folder at each start, as {@code before-start.txt} names them: a jar and what it
     * is given, a line each, run in the folder. MangoPack's writes one settings file into those of its mods.
     */
    private static void before(Path java, Path dir) throws IOException, InterruptedException {
        Path list = dir.resolve(BEFORE);
        for (String line : Files.exists(list) ? Files.readAllLines(list, StandardCharsets.UTF_8) : new ArrayList<String>()) {
            if (line.trim().isEmpty() || line.startsWith("#")) {
                continue;
            }
            List<String> command = new ArrayList<String>(Arrays.asList(java.toString(), "-Duser.language=en", "-jar"));
            command.addAll(Arrays.asList(line.trim().split("\\s+")));
            int code = new ProcessBuilder(command).directory(dir.toFile()).inheritIO().start().waitFor();
            if (code != 0) {
                throw new IOException(BEFORE + ": \"" + line.trim() + "\" ended with an error (" + code + ").");
            }
        }
    }

    /** The oldest Java the pack in this jar runs on. */
    private static int least() throws IOException {
        try (InputStream in = HostStarter.class.getResourceAsStream("/" + JAVA)) {
            return in == null ? PackInstance.JAVA_MAJOR
                    : Integer.parseInt(new String(ArchiveWriter.readAll(in), StandardCharsets.UTF_8).trim());
        }
    }

    static String folderName(String jar) {
        return jar.toLowerCase(Locale.ROOT).endsWith(".jar") ? jar.substring(0, jar.length() - 4) : jar + "-folder";
    }

    /** The pack's files by their path in the folder; none in a jar written without {@code --pack}. */
    private static List<String> packFiles() throws IOException {
        List<String> out = new ArrayList<String>();
        try (InputStream in = HostStarter.class.getResourceAsStream("/" + LIST)) {
            if (in != null) {
                for (String line : new String(ArchiveWriter.readAll(in), StandardCharsets.UTF_8).split("\n")) {
                    if (!line.isEmpty()) {
                        out.add(line);
                    }
                }
            }
        }
        return out;
    }

    /**
     * Writes the pack once, the first line of the list being its build. A folder of another build, or with files that
     * are not this jar's, is left as it is: a world opened with other mods loses what the missing ones owned.
     */
    static void unpack(Path dir, List<String> list) throws IOException {
        Path done = dir.resolve(BUILD);
        Path begun = dir.resolve(UNFINISHED);
        String build = list.get(0);
        if (Files.exists(done)) {
            if (!build.equals(new String(Files.readAllBytes(done), StandardCharsets.UTF_8).trim())) {
                throw new IOException("This folder was made by another build of the host. Rename it, start this one again, stop"
                        + " it, and copy saves, server.properties, ops.txt and white-list.txt from the old folder.");
            }
            return;
        }
        if (!Files.exists(begun)) {
            try (java.nio.file.DirectoryStream<Path> any = Files.newDirectoryStream(dir)) {
                if (any.iterator().hasNext()) {
                    throw new IOException("This folder has files of its own. Name an empty or a new one with --dir.");
                }
            }
        }
        Files.write(begun, ArchiveWriter.utf8(build));
        HostBanner.say("Unpacking the mods, once");
        for (String name : list.subList(1, list.size())) {
            Path file = dir.resolve(name).normalize();
            if (!file.startsWith(dir)) {
                throw new IOException("The pack names a file outside its folder: " + name);
            }
            Files.createDirectories(file.getParent());
            try (InputStream in = HostStarter.class.getResourceAsStream("/" + PACK + name)) {
                if (in == null) {
                    throw new IOException("This jar is not whole, " + name + " is missing. Download it again.");
                }
                Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Files.move(begun, done, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Beta's name service is gone, so the official default would refuse everybody. */
    static void settings(Path dir) throws IOException {
        for (String name : Arrays.asList("ops.txt", "white-list.txt", "banned-players.txt", "banned-ips.txt")) {
            Path list = dir.resolve(name);
            if (Files.notExists(list)) Files.createFile(list);
        }
        Path file = dir.resolve("server.properties");
        if (Files.notExists(file)) {
            Files.write(file, ArchiveWriter.utf8("server-ip=127.0.0.1\nserver-port=25565\nlevel-name=world\nonline-mode=false\n"
                    + "white-list=false\n"), java.nio.file.StandardOpenOption.CREATE_NEW);
            HostBanner.say("Wrote server.properties for 127.0.0.1. Without Lazuria accounts, player names are unverified."
                    + " A whitelist alone cannot authenticate them. Keep this port private.");
        }
    }

    private static int start(Path program, String heap, boolean raw, Path dir, List<Path> classPath) throws IOException,
            InterruptedException {
        StringBuilder cp = new StringBuilder();
        for (Path jar : classPath) {
            cp.append(cp.length() == 0 ? "" : java.io.File.pathSeparator).append(jar);
        }
        List<String> command = new ArrayList<String>(Arrays.asList(program.toString(), "-Xmx" + heap,
                "-Djava.awt.headless=true", "-Dfabric.fixPackageAccess=true", "-Dfabric.gameVersion=b1.7.3",
                "-Dlazuria.host.managed=true", "-Dlazuria.host.join=off")); // the pack's own files are the guests', which join
        for (Profile profile : ServiceLoader.load(Profile.class, HostStarter.class.getClassLoader())) {
            if (profile.tools()) command.add("-Dlazuria.host.tools=" + self().toAbsolutePath());
        }
        command.addAll(Arrays.asList(PackInstance.JVM_OPTIONS.split(" ")));
        if (raw) {
            command.add("-Dlazuria.host.console=raw");
        }
        command.addAll(Arrays.asList("-cp", cp.toString(), "lazuria.launch.Launch", "host", "--gameDir", dir.toString()));
        HostBanner.say("Starting the game. The first time takes some minutes.");
        final Process game = HostSecret.game(new ProcessBuilder(command), dir).directory(dir.toFile()).inheritIO().start();
        Thread end = new Thread("Host end") {
            @Override
            public void run() {
                if (!HostJava.windows()) { // there a console's Ctrl+C reaches the game itself, and destroy() would cut its saving short
                    game.destroy();
                }
                try {
                    game.waitFor();
                } catch (InterruptedException ended) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        Runtime.getRuntime().addShutdownHook(end);
        int code = game.waitFor();
        try {
            Runtime.getRuntime().removeShutdownHook(end);
        } catch (IllegalStateException closing) {
            return 0;
        }
        if (code != 0 && code != 75) {
            HostBanner.fail("The server ended with an error (" + code + "). What happened is in " + dir.resolve("console.log"));
        }
        return code;
    }

    private static Path self() {
        try {
            return Paths.get(HostStarter.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (java.net.URISyntaxException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
