package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Installs a Beta 1.7.3 Lazuria server directory with SHA-256 verification of minecraft_server.jar. */
final class ServerInstaller {
    private static final List<String> DEP_KEYS = Arrays.asList(
            "asm", "asm-tree", "asm-commons", "asm-analysis", "asm-util", "fabric-loader", "mixin", "calamus");

    private ServerInstaller() {
    }

    static Path install(
            DepsManifest deps, Path targetDir, Path officialServerJar, List<Path> depDirs, boolean allowFetch)
            throws IOException {
        if (officialServerJar != null) {
            verifyOfficialServerJar(officialServerJar);
        }
        Path libDir = targetDir.resolve("libraries");
        Path modsDir = targetDir.resolve("mods");
        Files.createDirectories(libDir);
        Files.createDirectories(modsDir);

        byte[] launchJar = deps.readPackagedLoaderJar(
                "lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar");
        byte[] serverModJar = deps.readPackagedLoaderJar(
                "lazuria-loader-b1.7.3-server-" + DepsManifest.LOADER_VERSION + ".jar");
        Files.write(libDir.resolve("lazuria-loader-launch-" + DepsManifest.LOADER_VERSION + ".jar"), launchJar);
        Files.write(modsDir.resolve("lazuria-loader-b1.7.3-server-" + DepsManifest.LOADER_VERSION + ".jar"),
                serverModJar);

        for (String key : DEP_KEYS) {
            DepsManifest.Entry entry = deps.get(key);
            byte[] bytes = deps.resolveDepBytes(key, depDirs, allowFetch);
            Files.write(libDir.resolve(entry.fileName), bytes);
        }

        if (officialServerJar != null) {
            Files.copy(officialServerJar, targetDir.resolve("minecraft_server.jar"),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }

        Files.write(targetDir.resolve("NOTICES"), deps.readNotices());
        Files.write(targetDir.resolve("LICENSE"), deps.readLicense());

        Path launchSh = targetDir.resolve("launch.sh");
        Files.write(launchSh, ArchiveWriter.utf8(launchShellScript()));
        makeExecutable(launchSh);
        Files.write(targetDir.resolve("launch.cmd"), ArchiveWriter.utf8(launchCmdScript()));
        return launchSh;
    }

    static void verifyOfficialServerJar(Path jarPath) throws IOException {
        if (!Files.isRegularFile(jarPath)) {
            throw new IOException("missing official minecraft_server.jar: " + jarPath);
        }
        String actual = ArchiveWriter.sha256Hex(Files.readAllBytes(jarPath));
        if (!DepsManifest.OFFICIAL_SERVER_SHA256.equals(actual)) {
            throw new IOException("refusing minecraft_server.jar (" + jarPath + "): SHA-256 "
                    + actual + " does not match official b1.7.3 server " + DepsManifest.OFFICIAL_SERVER_SHA256);
        }
    }

    static String launchShellScript() {
        String expected = DepsManifest.OFFICIAL_SERVER_SHA256;
        return "#!/usr/bin/env sh\n"
                + "set -eu\n"
                + "BASE_DIR=$(CDPATH= cd -- \"$(dirname -- \"$0\")\" && pwd)\n"
                + "SERVER_JAR=${LAZURIA_SERVER_JAR:-$BASE_DIR/minecraft_server.jar}\n"
                + "case \"$SERVER_JAR\" in /*) ;; *) SERVER_JAR=$PWD/$SERVER_JAR ;; esac\n"
                + "cd \"$BASE_DIR\"\n"
                + "EXPECTED_SHA256=" + expected + "\n"
                + "if [ ! -f \"$SERVER_JAR\" ]; then\n"
                + "  echo \"Refusing launch: missing $SERVER_JAR (supply official b1.7.3 minecraft_server.jar, "
                + "SHA-256 $EXPECTED_SHA256).\" >&2\n"
                + "  exit 1\n"
                + "fi\n"
                + "if command -v sha256sum >/dev/null 2>&1; then\n"
                + "  HASH=$(sha256sum \"$SERVER_JAR\")\n"
                + "elif command -v shasum >/dev/null 2>&1; then\n"
                + "  HASH=$(shasum -a 256 \"$SERVER_JAR\")\n"
                + "else\n"
                + "  echo \"Install sha256sum or shasum to verify minecraft_server.jar.\" >&2\n"
                + "  exit 1\n"
                + "fi\n"
                + "ACTUAL_SHA256=${HASH%% *}\n"
                + "if [ \"$ACTUAL_SHA256\" != \"$EXPECTED_SHA256\" ]; then\n"
                + "  echo \"Refusing launch: $SERVER_JAR SHA-256 ($ACTUAL_SHA256) does not match official "
                + "b1.7.3 server ($EXPECTED_SHA256).\" >&2\n"
                + "  exit 1\n"
                + "fi\n"
                + "JAVA_BIN=${JAVA_HOME:+$JAVA_HOME/bin/}java\n"
                + "exec \"$JAVA_BIN\" -Xmx1g -Dfabric.gameVersion=b1.7.3 -Dfabric.fixPackageAccess=true "
                + "-Dfabric.gameJarPath=\"$SERVER_JAR\" -cp \"$BASE_DIR/libraries/*\" "
                + "lazuria.launch.Launch server nogui \"$@\"\n";
    }

    static String launchCmdScript() {
        String expected = DepsManifest.OFFICIAL_SERVER_SHA256;
        return "@echo off\r\n"
                + "setlocal DisableDelayedExpansion\r\n"
                + "set \"BASE_DIR=%~dp0\"\r\n"
                + "cd /d \"%BASE_DIR%\" || exit /b 1\r\n"
                + "set \"SERVER_JAR=%BASE_DIR%minecraft_server.jar\"\r\n"
                + "set \"ACTUAL=\"\r\n"
                + "if not exist \"%SERVER_JAR%\" (\r\n"
                + "  echo Missing minecraft_server.jar ^(expected SHA-256 " + expected + "^) >&2\r\n"
                + "  exit /b 1\r\n"
                + ")\r\n"
                + "for /f \"skip=1 tokens=1\" %%H in ('certutil -hashfile \"%SERVER_JAR%\" SHA256') do (\r\n"
                + "  if not defined ACTUAL set ACTUAL=%%H\r\n"
                + ")\r\n"
                + "if /i not \"%ACTUAL%\"==\"" + expected + "\" (\r\n"
                + "  echo Refusing launch: minecraft_server.jar SHA-256 %ACTUAL% does not match " + expected
                + " >&2\r\n"
                + "  exit /b 1\r\n"
                + ")\r\n"
                + "java -Xmx1g -Dfabric.gameVersion=b1.7.3 -Dfabric.fixPackageAccess=true "
                + "\"-Dfabric.gameJarPath=%SERVER_JAR%\" -cp \"%BASE_DIR%libraries\\*\" "
                + "lazuria.launch.Launch server nogui %*\r\n";
    }

    private static void makeExecutable(Path file) {
        try {
            Set<PosixFilePermission> perms = EnumSet.of(
                    PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE,
                    PosixFilePermission.GROUP_READ, PosixFilePermission.GROUP_EXECUTE,
                    PosixFilePermission.OTHERS_READ, PosixFilePermission.OTHERS_EXECUTE);
            Files.setPosixFilePermissions(file, perms);
        } catch (UnsupportedOperationException ignored) {
        } catch (IOException ignored) {
        }
    }
}
