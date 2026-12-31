package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class PackTests {
    private PackTests() {
    }

    public static void testInstallerRejectsAMissingOrMisspeltOption() throws IOException {
        for (String[] args : new String[][] {{"prism", "--pak", "."}, {"prism", "--name", "Game"},
                {"client", "--mc-dir"}, {"server", "--dir", "--fetch"}, {"server", "--fetch", "--fetch"}}) {
            try {
                InstallerCli.run(args);
                throw new AssertionError("accepted " + java.util.Arrays.toString(args));
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("--"), expected.getMessage());
            }
        }
    }

    public static void testShipOnlyAPreparedGuestFolder() throws Exception {
        Path root = Files.createTempDirectory("friends");
        Path game = Files.createDirectories(root.resolve("client"));
        Path zip = root.resolve("friend.zip");
        Path config = game.resolve("lazuria.toml");
        PackInstance pack = new PackInstance(game, null, "Friends");
        Files.write(config, ArchiveWriter.utf8("[host]\njoin = true\n"));
        check(pack.files(zip).containsKey(".minecraft/lazuria.toml"), "guest settings missing");
        refused(pack, game.resolve("friend.zip"), "--out");
        for (String file : new String[] {"saves/town/level.dat", "versions/1.2.5/1.2.5.jar", "server.properties",
                "ops.txt", "launcher_accounts.json", "lazuria.toml", "auth/acme.properties", "auth/accounts.txt",
                "auth/acme/accounts/test.json", "server.p12", "store.pfx", "privkey.pem", "domain.key"}) {
            Path privateFile = game.resolve(file);
            Files.createDirectories(privateFile.getParent());
            Files.write(privateFile, ArchiveWriter.utf8("[rcon]\npassword = \"example\"\n"));
            refused(pack, zip, file);
            Files.delete(privateFile);
        }
        check(!Files.exists(zip), "a refusal must leave no partial ZIP");
    }

    static void refused(PackInstance pack, Path zip, String problem) throws IOException {
        try {
            pack.files(zip);
            throw new AssertionError("accepted " + problem);
        } catch (IOException expected) {
            check(expected.getMessage().contains(problem), expected.getMessage());
        }
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}
