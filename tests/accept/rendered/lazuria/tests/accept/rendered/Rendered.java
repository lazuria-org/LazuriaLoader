package lazuria.tests.accept.rendered;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Runs a client that really draws, on a display of its own, and judges it: {@code INSTANCE SCRIPT OUT
 * [option=value...]}. INSTANCE is an unpacked launcher instance ({@code .minecraft}, {@code libraries},
 * {@code instance.cfg}), as the installer writes it; SCRIPT is an {@code EyeScript}; OUT receives the frames and
 * {@code client.log}. Options: {@code window} (854x480), {@code screen} (the display, 1920x1080), {@code scale}
 * (0 to 3: the GUI scale), {@code volume} (0.0; above it the game starts its sound, into no device), {@code player} (a name), {@code heap} (1536m), {@code seconds} (1800), {@code
 * hang} (180), {@code live} (true: a command that fails does not end the run), {@code loader} (a {@code target/loader/dist} whose loader replaces the instance's), {@code
 * jvm} (more JVM options), {@code java} (the home of a Java 8, for a pack that runs on it: MangoPack alone); for a reference without this loader, {@code main} (another main class), {@code drop} (a
 * pattern of archive names to leave off the class path) {@code add} (archives to put on it) and {@code
 * names} (the mapping archive of the names that reference runs under).
 *
 * <p>The display is a virtual KWin with Xwayland: hardware OpenGL, no window on the desktop. The client runs with no
 * session bus, no sound server and a runtime folder of its own, so nothing of it reaches the desktop.
 */
public final class Rendered {
    private static final Pattern STACK = Pattern.compile("(^\\S*(Exception|Error)\\b.*)|(^\\s+at .*)|(^Caused by.*)");
    private final Path root;
    private final Path instance;
    private final Path out;
    private final Map<String, String> options = new TreeMap<>();

    private Rendered(Path root, String[] args) {
        this.root = root;
        this.instance = Path.of(args[0]).toAbsolutePath();
        this.out = Path.of(args[2]).toAbsolutePath();
        for (String option : Arrays.copyOfRange(args, 3, args.length)) {
            options.put(option.substring(0, option.indexOf('=')), option.substring(option.indexOf('=') + 1));
        }
    }

    /** Called by {@code RenderedClient} with the repository root, the compiled classes and the arguments. */
    public static void main(Path root, Path classes, String[] args) throws Exception {
        if (args.length < 3) {
            throw new IllegalArgumentException("usage: RenderedClient.java INSTANCE SCRIPT OUT [option=value...]");
        }
        System.exit(new Rendered(root, args).run(classes, Path.of(args[1]).toAbsolutePath()));
    }

    private int run(Path classes, Path script) throws IOException, InterruptedException {
        Files.createDirectories(out);
        Path run = Files.createDirectories(out.resolve("runtime"));
        Files.setPosixFilePermissions(run, java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
        Path natives = natives(out.resolve("natives"));
        Path lwjgl = out.resolve("lwjgl-eyes.jar");
        LwjglEyes.write(prism("lwjgl", ".jar"), classes, lwjgl, !options.getOrDefault("input", "script").equals("display"));
        settings(instance.resolve(".minecraft/options.txt"));
        Path silent = Files.writeString(out.resolve("asound.conf"), "pcm.!default { type null }\nctl.!default { type null }\n");

        List<String> client = client(lwjgl, natives, script);
        Path start = out.resolve("client.sh");
        Files.writeString(start, "#!/bin/sh\nunset WAYLAND_DISPLAY DBUS_SESSION_BUS_ADDRESS\ncd " + quote(instance
                .resolve(".minecraft").toString()) + "\n" + client.stream().map(Rendered::quote).collect(
                Collectors.joining(" ")) + " > " + quote(out.resolve("client.log").toString()) + " 2>&1\necho $? > "
                + quote(out.resolve("status").toString()) + "\n");
        Files.deleteIfExists(out.resolve("status"));
        String[] size = options.getOrDefault("screen", "1920x1080").split("x");
        ProcessBuilder display = new ProcessBuilder("dbus-run-session", "kwin_wayland", "--virtual", "--xwayland",
                "--width", size[0], "--height", size[1], "--no-lockscreen", "--no-global-shortcuts", "--socket",
                "lazuria-rendered", "--exit-with-session", "/bin/sh " + start);
        Map<String, String> env = display.environment();
        env.keySet().removeAll(List.of("DISPLAY", "WAYLAND_DISPLAY", "DBUS_SESSION_BUS_ADDRESS", "PULSE_SERVER"));
        env.put("XDG_RUNTIME_DIR", run.toString());
        env.put("ALSOFT_DRIVERS", "null");
        env.put("ALSA_CONFIG_PATH", silent.toString());
        env.put("HOME", Files.createDirectories(out.resolve("home")).toString());
        display.redirectErrorStream(true).redirectOutput(out.resolve("display.log").toFile());
        Process process = display.start();
        Thread stop = new Thread(() -> end(process));
        Runtime.getRuntime().addShutdownHook(stop);
        boolean ended = process.waitFor(Long.parseLong(options.getOrDefault("seconds", "1800")), TimeUnit.SECONDS);
        end(process);
        return judge(ended);
    }

    private static void end(Process process) {
        process.descendants().forEach(ProcessHandle::destroy);
        process.destroy();
    }

    /** The launcher's command line: the instance's libraries and JVM options, the loader of this build if asked. */
    private List<String> client(Path lwjgl, Path natives, Path script) throws IOException {
        Path deps = root.resolve("local/loader-deps");
        List<Path> path = new ArrayList<>(List.of(lwjgl, prism("lwjgl_util", ".jar")));
        String loader = options.get("loader");
        try (Stream<Path> files = Files.list(instance.resolve("libraries"))) {
            path.addAll(files.filter(p -> p.toString().endsWith(".jar") && (loader == null || !p.getFileName().toString()
                    .startsWith("lazuria-loader"))).sorted().toList());
        }
        if (loader != null) {
            Path dist = Path.of(loader).toAbsolutePath();
            path.add(dist.resolve("lazuria-loader-launch-0.1.0.jar"));
            Files.copy(dist.resolve("lazuria-loader-b1.7.3-client-0.1.0.jar"), instance.resolve(
                    ".minecraft/mods/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try (Stream<Path> files = Files.list(deps)) {
            path.addAll(files.filter(p -> p.getFileName().toString().matches(
                    "(fabric-loader|asm|sponge-mixin|calamus-intermediary-gen2-b1\\.7\\.3).*\\.jar")).sorted().toList());
        }
        path.add(root.resolve("local/game/minecraft-b1.7.3-client.jar"));
        path.removeIf(p -> options.containsKey("drop") && p.getFileName().toString().matches(options.get("drop")));
        for (String more : options.containsKey("add") ? options.get("add").split(":") : new String[0]) {
            path.add(Path.of(more).toAbsolutePath());
        }
        List<String> command = new ArrayList<>(List.of(options.getOrDefault("java", System.getProperty(
                "java.home")) + "/bin/java", "-Xmx"
                + options.getOrDefault("heap", "1536m")));
        for (String line : Files.readAllLines(instance.resolve("instance.cfg"))) {
            if (line.startsWith("JvmArgs=")) {
                command.addAll(Arrays.asList((options.containsKey("java") ? line.replaceAll("--add-(opens|exports) +[^ \"]+", "")
                        : line).substring(8).replace("\"", "").trim().split(" +")));
            }
        }
        if (options.containsKey("jvm")) {
            command.addAll(Arrays.asList(options.get("jvm").split(" +")));
        }
        command.add("-Deye.names=" + options.getOrDefault("names", ""));
        command.addAll(List.of("-Djava.library.path=" + natives, "-Dorg.lwjgl.librarypath=" + natives,
                "-Duser.home=" + out.resolve("home"), "-Deye.out=" + out, "-Deye.script=" + script,
                "-Deye.hang=" + options.getOrDefault("hang", "180"), "-Deye.live=" + options.getOrDefault("live", "false"),
                "-Deye.calamus=" + find(deps,
                        "calamus-intermediary-gen2-b1.7.3"), "-Deye.feather=" + find(deps, "feather-gen2-b1.7.3"), "-cp",
                path.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator)),
                options.getOrDefault("main", "lazuria.launch.Launch")));
        if (!options.containsKey("main")) {
            command.add("client");
        }
        command.addAll(List.of(options.getOrDefault("player", "Eye"), "-", "--gameDir", instance.resolve(".minecraft")
                .toString(), "--assetsDir", out.resolve("assets").toString()));
        String[] window = options.getOrDefault("window", "854x480").split("x");
        command.addAll(List.of("--width", window[0], "--height", window[1]));
        return command;
    }

    private void settings(Path file) throws IOException {
        List<String> lines = new ArrayList<>(Files.exists(file) ? Files.readAllLines(file) : List.of());
        Map<String, String> set = new TreeMap<>(Map.of("music", options.getOrDefault("volume", "0.0"), "sound",
                options.getOrDefault("volume", "0.0")));
        if (options.containsKey("scale")) {
            set.put("guiScale", options.get("scale"));
        }
        lines.removeIf(line -> set.containsKey(line.split(":")[0]));
        set.forEach((key, value) -> lines.add(key + ":" + value));
        Files.write(file, lines);
    }

    private int judge(boolean ended) throws IOException {
        List<String> log = Files.exists(out.resolve("client.log")) ? Files.readAllLines(out.resolve("client.log"),
                java.nio.charset.StandardCharsets.ISO_8859_1) : List.of();
        String status = Files.exists(out.resolve("status")) ? Files.readString(out.resolve("status")).trim() : "none";
        boolean passed = ended && status.equals("0") && log.stream().anyMatch(l -> l.startsWith("[eye] done"));
        if (!passed) {
            List<String> stacks = log.stream().filter(l -> STACK.matcher(l).find() || l.startsWith("[eye]")).toList();
            stacks.subList(Math.max(0, stacks.size() - 120), stacks.size()).forEach(System.out::println);
        }
        try (Stream<Path> files = Files.list(out)) {
            files.filter(p -> p.toString().endsWith(".png")).sorted().forEach(System.out::println);
        }
        System.out.println("rendered client: " + (passed ? "passed" : "FAILED (status " + status + (ended ? "" : ", out of time")
                + ")") + ", log " + out.resolve("client.log"));
        return passed ? 0 : 1;
    }

    private static String find(Path folder, String prefix) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(p -> p.getFileName().toString().startsWith(prefix)).findFirst().orElseThrow().toString();
        }
    }

    /** An LWJGL archive of the launcher ({@code LAZURIA_LWJGL}, or Prism Launcher's downloads). */
    private static Path prism(String artifact, String end) throws IOException {
        String set = System.getenv("LAZURIA_LWJGL");
        Path folder = set != null ? Path.of(set) : Path.of(System.getProperty("user.home"),
                ".local/share/PrismLauncher/libraries/org/lwjgl/lwjgl");
        try (Stream<Path> walk = Files.walk(folder)) {
            return walk.filter(p -> p.getFileName().toString().startsWith(artifact + "-2") && p.toString().endsWith(end))
                    .findFirst().orElseThrow(() -> new IOException("no " + artifact + " under " + folder));
        }
    }

    private static Path natives(Path folder) throws IOException {
        Files.createDirectories(folder);
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(prism("lwjgl-platform", "natives-linux.jar")))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                String name = entry.getName().replace("liblwjgl-linux-amd64.so", "liblwjgl64.so")
                        .replace("libopenal-amd64.so", "libopenal64.so");
                for (String as : name.endsWith(".so") ? List.of(entry.getName(), name) : List.<String>of()) {
                    if (!Files.exists(folder.resolve(as))) {
                        try (OutputStream file = Files.newOutputStream(folder.resolve(as))) {
                            copy(zip, file);
                        }
                    }
                }
            }
        }
        return folder;
    }

    private static void copy(InputStream in, OutputStream to) throws IOException {
        in.transferTo(to);
    }

    private static String quote(String s) {
        return "'" + s.replace("'", "'\\''") + "'";
    }
}
