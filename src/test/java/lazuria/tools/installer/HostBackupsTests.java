package lazuria.tools.installer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;

public final class HostBackupsTests {
    private HostBackupsTests() { }

    public static void testSnapshotRotationAndPrivateFiles() throws IOException {
        Path root = Files.createTempDirectory("friends-backup");
        Path world = Files.createDirectories(root.resolve("saves/friends"));
        Files.write(world.resolve("level.dat"), new byte[] {1, 2, 3});
        Path account = Files.createDirectories(root.resolve("auth"));
        Files.write(account.resolve("accounts.txt"), new byte[] {4});
        Files.write(account.resolve("acme.password"), new byte[] {5});
        Files.write(root.resolve("server.properties"), ArchiveWriter.utf8("lazuria-backups=1\n"));
        try (HostBackups backup = new HostBackups(root)) {
            backup.snapshot();
            Files.write(root.resolve("backups/personal.zip"), new byte[] {6});
            Files.write(world.resolve("level.dat"), new byte[] {7});
            backup.snapshot();
            Files.delete(world.resolve("level.dat"));
            try {
                backup.snapshot();
                throw new AssertionError("missing world accepted");
            } catch (IOException expected) {
                if (!expected.getMessage().contains("Incomplete backup")) throw expected;
            }
        }
        Path folder = root.resolve("backups");
        if (!Files.exists(folder.resolve("personal.zip"))) throw new AssertionError();
        try (java.util.stream.Stream<Path> files = Files.list(folder)) {
            Path[] copies = files.filter(p -> p.getFileName().toString().startsWith("lazuria-")).toArray(Path[]::new);
            if (copies.length != 1) throw new AssertionError();
            try (ZipFile zip = new ZipFile(copies[0].toFile())) {
                if (zip.getEntry("auth/acme.password") != null || zip.getEntry("auth/accounts.txt") == null
                        || zip.getInputStream(zip.getEntry("saves/friends/level.dat")).read() != 7) throw new AssertionError();
            }
        }
    }
}
