package lazuria.tests.accept;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * One game process of the acceptance, in its own folder ({@code DIR/.minecraft} is the game directory, and
 * {@code DIR} its home and working directory): the dedicated host ({@code Launch host}) or a headless guest.
 * Each gets the same mods: the jar-mods in MultiMC's order in {@code jarmods.list}, the loader, the
 * ModLoader mod and the Fabric mod in {@code mods/}. Only this process is ever stopped: no process is
 * looked up by name.
 */
final class Peer {
    final String name;
    final Path dir;
    final Path game;
    final Path log;
    /** The process's working directory: {@code DIR}, or the game directory when a pack plays as MultiMC runs it. */
    Path workDir;
    private Process process;

    /**
     * The JVM a peer runs in: its {@code java} binary, its heap flag, flags of its own and the class path it
     * brings ahead of the loader's (a null-GL LWJGL, StationAPI's libraries).
     */
    record Jvm(Path java, String heap, List<String> flags, List<Path> classPath) {
    }

    Peer(String name, Path dir) {
        this.name = name;
        this.dir = dir;
        this.game = dir.resolve(".minecraft");
        this.log = dir.resolve(name + ".log");
        this.workDir = dir;
    }

    /**
     * Lays out the game directory with the acceptance's jar-mods and ModLoader mod, the loader, {@code mods}
     * (the other archives of {@code mods/}) and {@code files} (copied into the game directory). With
     * {@code -Daccept.layout=mods} the jar-mods are in {@code mods/} too, with no order written down.
     */
    void install(AcceptInputs in, FixtureBuild fixtures, List<Path> mods, List<Path> files) throws IOException {
        String folder = "mods".equals(System.getProperty("accept.layout")) ? "mods/" : "jarmods/";
        Files.createDirectories(game.resolve(folder));
        Files.createDirectories(game.resolve("mods"));
        StringBuilder list = new StringBuilder("# MultiMC component order\n");
        for (Map.Entry<String, Path> jarMod : in.jarMods.entrySet()) {
            Files.copy(jarMod.getValue(), game.resolve(folder + jarMod.getKey() + ".zip"));
            list.append("jarmods/").append(jarMod.getKey()).append(".zip\n");
        }
        Files.copy(fixtures.forgeJarMod, game.resolve(folder + "lzfix-forge.zip"));
        list.append("jarmods/lzfix-forge.zip\n");
        if (folder.equals("jarmods/")) {
            Files.writeString(game.resolve("jarmods.list"), list.toString());
        }
        Files.copy(in.loader.resolve("dist/lazuria-loader-b1.7.3-client-0.1.0.jar"),
                game.resolve("mods/lazuria-loader-b1.7.3-client-0.1.0.jar"));
        Files.copy(fixtures.modLoaderMod, game.resolve("mods/lzfix-modloader.zip"));
        for (Path mod : mods) {
            Files.copy(mod, game.resolve("mods").resolve(mod.getFileName()));
        }
        for (Path file : files) {
            Files.copy(file, game.resolve(file.getFileName()));
        }
        Files.writeString(game.resolve("options.txt"), "music:0.0\nsound:0.0\n");
    }

    void writeFile(String file, String text) throws IOException {
        Files.writeString(game.resolve(file), text);
    }

    /**
     * Starts {@code jvm}: {@code main} and its arguments after the common flags and {@code properties}, with
     * {@code extraClassPath}, the JVM's own class path, the loader and its dependencies and the client JAR.
     */
    void start(AcceptInputs in, Jvm jvm, List<Path> extraClassPath, List<String> properties, String main,
            String... args) throws IOException {
        List<String> classPath = new ArrayList<>();
        extraClassPath.forEach(p -> classPath.add(p.toString()));
        jvm.classPath().forEach(p -> classPath.add(p.toString()));
        for (String jar : List.of("fabric-loader-0.19.3.jar", "asm-9.10.1.jar", "asm-analysis-9.10.1.jar",
                "asm-commons-9.10.1.jar", "asm-tree-9.10.1.jar", "asm-util-9.10.1.jar",
                "sponge-mixin-0.17.3+mixin.0.8.7.jar", "calamus-intermediary-gen2-b1.7.3-v2.jar")) {
            classPath.add(in.dep(jar).toString());
        }
        classPath.add(in.loader.resolve("dist/lazuria-loader-launch-0.1.0.jar").toString());
        classPath.add(in.client.toString());
        List<String> command = new ArrayList<>(List.of(jvm.java().toString(), jvm.heap(), "-Djava.awt.headless=true",
                "-Duser.home=" + dir, "-Dhttp.proxyHost=127.0.0.1", "-Dhttp.proxyPort=9", "-Dfabric.gameVersion=b1.7.3"));
        command.addAll(jvm.flags());
        command.addAll(properties);
        command.addAll(List.of("-cp", String.join(java.io.File.pathSeparator, classPath), main));
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command).directory(workDir.toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile());
        builder.environment().put("ALSOFT_DRIVERS", "null");
        builder.environment().remove("DISPLAY");
        process = builder.start();
    }

    /** A console line on the process's standard input (the dedicated host's console). */
    void console(String line) throws IOException {
        OutputStream stdin = process.getOutputStream();
        stdin.write((line + "\n").getBytes(StandardCharsets.UTF_8));
        stdin.flush();
    }

    String logText() throws IOException {
        return Files.exists(log) ? Files.readString(log, StandardCharsets.ISO_8859_1) : "";
    }

    boolean alive() {
        return process != null && process.isAlive();
    }

    /** Waits until the log holds {@code marker}; fails when the process ends first or time runs out. */
    String await(String marker, long seconds) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (System.nanoTime() < deadline) {
            String text = logText();
            int at = text.indexOf(marker);
            if (at >= 0) {
                int end = text.indexOf('\n', at);
                return text.substring(at, end < 0 ? text.length() : end);
            }
            if (!alive()) {
                throw new IllegalStateException(name + " ended (exit " + process.exitValue() + ") before '" + marker
                        + "': " + log);
            }
            Thread.sleep(200);
        }
        throw new IllegalStateException(name + " did not log '" + marker + "' in " + seconds + " s: " + log);
    }

    /** Waits for the process to end on its own; stops it after {@code seconds}. Returns its exit value. */
    int waitFor(long seconds) throws InterruptedException {
        if (!process.waitFor(seconds, TimeUnit.SECONDS)) {
            stop();
            throw new IllegalStateException(name + " did not end in " + seconds + " s: " + log);
        }
        return process.exitValue();
    }

    /** Ends this process and its children, if it still runs. */
    void stop() throws InterruptedException {
        if (process == null || !process.isAlive()) {
            return;
        }
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
        process.waitFor(30, TimeUnit.SECONDS);
    }
}
