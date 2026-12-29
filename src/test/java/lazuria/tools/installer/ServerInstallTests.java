package lazuria.tools.installer;

import static lazuria.tools.installer.PackTests.check;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class ServerInstallTests {
    private ServerInstallTests() {
    }

    public static void testServerScriptsRunBesideTheWorld() {
        String sh = ServerInstaller.launchShellScript();
        String cmd = ServerInstaller.launchCmdScript();
        check(sh.contains("cd \"$BASE_DIR\"") && sh.contains("shasum -a 256") && sh.contains("sha256sum"), sh);
        check(cmd.contains("cd /d \"%BASE_DIR%\" || exit /b 1") && cmd.contains("DisableDelayedExpansion")
                && cmd.contains("set \"ACTUAL=\""), cmd);
        for (String script : new String[] {sh, cmd}) {
            int check = script.indexOf(DepsManifest.OFFICIAL_SERVER_SHA256);
            check(check >= 0 && check < script.indexOf("lazuria.launch.Launch server nogui"), script);
        }
    }

    public static void testInvalidServerJarLeavesInstallationAlone() throws IOException {
        Path root = Files.createTempDirectory("test server!");
        Path bad = Files.write(root.resolve("bad.jar"), new byte[0]);
        Path server = root.resolve("server");
        try {
            ServerInstaller.install(DepsManifest.load(java.nio.file.Paths.get(".")), server, bad,
                    java.util.Collections.emptyList(), false);
            throw new AssertionError("an empty server JAR was installed");
        } catch (IOException expected) {
            check(expected.getMessage().contains("SHA-256") && !Files.exists(server), expected.toString());
        }
    }
}
