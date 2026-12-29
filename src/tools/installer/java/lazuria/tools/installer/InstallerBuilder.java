package lazuria.tools.installer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/** Compiles src/tools/installer Java 8 classes and packages lazuria-loader-installer-0.1.0.jar. */
public final class InstallerBuilder {
    private static final String VERSION = "0.1.0";

    private InstallerBuilder() {
    }

    public static void main(String[] arguments) throws Exception {
        Path root = Paths.get("").toAbsolutePath().normalize();
        Path dist = root.resolve("target/loader/dist");
        Path classes = root.resolve("target/loader/installer-classes");
        compile(root, classes);
        Path installerJar = packageInstallerJar(root, classes, dist.resolve("lazuria-loader-installer-" + VERSION + ".jar"));
        System.out.println("Built " + installerJar + " (" + Files.size(installerJar) + " bytes)");
    }

    private static void compile(Path root, Path classes) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("JDK compiler unavailable");
        }
        Files.createDirectories(classes);
        Path srcDir = root.resolve("src/tools/installer/java/lazuria/tools/installer");
        List<String> args = new ArrayList<String>(Arrays.asList(
                "--release", "8", "-encoding", "UTF-8", "-Xlint:all,-options", "-Werror",
                "-d", classes.toString()));
        for (Path p : Files.list(srcDir).sorted().collect(java.util.stream.Collectors.toList())) {
            if (p.toString().endsWith(".java")) {
                args.add(p.toString());
            }
        }
        int rc = compiler.run(null, null, System.err, args.toArray(new String[0]));
        if (rc != 0) {
            throw new IllegalStateException("javac failed with exit code " + rc);
        }
    }

    private static Path packageInstallerJar(Path root, Path classes, Path targetJar) throws IOException {
        Path dist = root.resolve("target/loader/dist");
        String[] loaderJars = {
                "lazuria-loader-launch-" + VERSION + ".jar",
                "lazuria-loader-b1.7.3-client-" + VERSION + ".jar",
                "lazuria-loader-b1.7.3-server-" + VERSION + ".jar",
                "lazuria-loader-nullgl-" + VERSION + ".jar"
        };
        Map<String, byte[]> entries = new LinkedHashMap<String, byte[]>();
        for (Path p : Files.walk(classes).filter(Files::isRegularFile).sorted()
                .collect(java.util.stream.Collectors.toList())) {
            entries.put(classes.relativize(p).toString().replace('\\', '/'), Files.readAllBytes(p));
        }
        entries.put("META-INF/NOTICES", Files.readAllBytes(root.resolve("src/tools/installer/NOTICES")));
        entries.put("META-INF/LICENSE", Files.readAllBytes(root.resolve("LICENSE")));
        entries.put("lazuria-installer/deps.properties", Files.readAllBytes(root.resolve("build/deps.properties")));
        for (String name : loaderJars) {
            Path jarPath = dist.resolve(name);
            if (!Files.isRegularFile(jarPath)) {
                throw new IllegalStateException("run `java build/Build.java check` before InstallerBuilder: "
                        + jarPath);
            }
            entries.put("lazuria-installer/jars/" + name, Files.readAllBytes(jarPath));
        }
        byte[] manifest = ("Manifest-Version: 1.0\r\nMain-Class: lazuria.tools.installer.InstallerCli\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8);
        ArchiveWriter.writeJar(targetJar, entries, manifest);
        return targetJar;
    }
}
