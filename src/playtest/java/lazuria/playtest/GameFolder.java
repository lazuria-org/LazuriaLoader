package lazuria.playtest;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lazuria.launch.Launch;

/** A player's game folder with small stand-in mods, and the launcher's {@code resolve} run on it as a program. */
final class GameFolder {
    private final Path dir;

    GameFolder() {
        try {
            dir = Files.createTempDirectory("lazuria-spec");
            Files.createDirectories(dir.resolve("mods"));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** An archive with one entry. */
    GameFolder mod(String file, String entry, String body) {
        try (OutputStream out = Files.newOutputStream(dir.resolve(file)); ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry(entry));
            zip.write(body.getBytes(StandardCharsets.ISO_8859_1));
            zip.closeEntry();
            return this;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** The resolver reads the class file and its declared methods. A string of method names is corrupt input. */
    GameFolder laterMod(String file) {
        try {
            Path source = dir.resolve("mod_IC2.java");
            String fixture = "abstract class BaseMod {} public abstract class mod_IC2 extends BaseMod {"
                    + " public abstract String getVersion(); public abstract void load(); }";
            Files.write(source, fixture.getBytes(StandardCharsets.UTF_8));
            int code = javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none",
                    "--release", "8", "-Xlint:-options", source.toString());
            if (code != 0) throw new IllegalStateException("Cannot compile test mod");
            return mod(file, "mod_IC2.class", new String(Files.readAllBytes(dir.resolve("mod_IC2.class")),
                    StandardCharsets.ISO_8859_1));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    GameFolder text(String file, String lines) {
        try {
            Files.write(dir.resolve(file), lines.getBytes(StandardCharsets.UTF_8));
            return this;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    boolean holds(String file) {
        return Files.exists(dir.resolve(file));
    }

    /** Runs {@code Launch resolve} from the packaged JAR and returns its exit code and what it printed. */
    Resolved resolve(String... flags) {
        try {
            Path jar = Paths.get(Launch.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            java.util.List<String> command = new java.util.ArrayList<>(java.util.Arrays.asList(
                    Paths.get(System.getProperty("java.home"), "bin", "java").toString(), "-cp", jar.toString(),
                    Launch.class.getName(), "resolve", "--gameDir", dir.toString()));
            command.addAll(java.util.Arrays.asList(flags));
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            process.getOutputStream().close();
            java.io.ByteArrayOutputStream text = new java.io.ByteArrayOutputStream();
            byte[] part = new byte[8192];
            try (InputStream in = process.getInputStream()) {
                for (int n = in.read(part); n >= 0; n = in.read(part)) {
                    text.write(part, 0, n);
                }
            }
            return new Resolved(process.waitFor(), new String(text.toByteArray(), StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        } catch (java.net.URISyntaxException | InterruptedException error) {
            throw new IllegalStateException(error);
        }
    }

    /** What the program answered. */
    static final class Resolved {
        final int exit;
        final String report;

        Resolved(int exit, String report) {
            this.exit = exit;
            this.report = report;
        }

        /** Whether some line of the report starts so. */
        boolean says(String start) {
            return report.startsWith(start) || report.contains("\n" + start);
        }
    }
}
