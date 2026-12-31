package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Optional cold snapshots. The launcher owns the folder until the child has stopped and the ZIP is verified. */
final class HostBackups implements AutoCloseable {
    private final Path root;
    private final int keep;
    private final FileChannel lock;

    HostBackups(Path root) throws IOException {
        this.root = root;
        Properties props = new Properties();
        Path file = root.resolve("server.properties");
        if (Files.isRegularFile(file)) {
            try (InputStream stream = Files.newInputStream(file)) {
                props.load(stream);
            } catch (IllegalArgumentException malformed) {
                throw new IOException("Cannot read server.properties. Check the property escapes.", malformed);
            }
        }
        String count = props.getProperty("lazuria-backups", "0").trim();
        if (!count.matches("[0-9]|[12][0-9]|30")) throw new IOException("Set lazuria-backups to 0 through 30.");
        keep = Integer.parseInt(count);
        if (keep == 0) {
            lock = null;
            return;
        }
        lock = FileChannel.open(root.resolve(".lazuria-backup.lock"), StandardOpenOption.WRITE,
                StandardOpenOption.CREATE, LinkOption.NOFOLLOW_LINKS);
        try {
            if (lock.tryLock() == null) throw new IOException("Another server owns this directory.");
        } catch (IOException | RuntimeException failure) {
            lock.close();
            throw failure;
        }
    }

    @Override public void close() throws IOException {
        if (lock != null) lock.close();
    }

    void snapshot() throws IOException {
        if (keep == 0 || !Files.isDirectory(root.resolve("saves"))) return;
        Path folder = root.resolve("backups");
        if (Files.isSymbolicLink(folder)) throw new IOException("Use a private backups folder.");
        Files.createDirectories(folder);
        Path temp = Files.createTempFile(folder, ".snapshot-", ".tmp");
        try {
            HostSecret.restrict(temp);
            try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(temp))) {
                zip.setLevel(1);
                for (String item : new String[] {"saves", "plugins", "mods", "config", "buildcraft", "redpower",
                        "stats", "auth/accounts.txt", "auth/reserved.txt", "permissions.properties", "server.properties",
                        "ops.txt", "white-list.txt", "banned-players.txt", "banned-ips.txt", "lazuria.toml",
                        "mod-options.properties", "server.jar"}) {
                    copy(root.resolve(item), zip);
                }
                try (java.nio.file.DirectoryStream<Path> options = Files.newDirectoryStream(root, "mod_*.props")) {
                    for (Path file : options) copy(file, zip);
                }
            }
            verify(temp);
            String name = "lazuria-" + System.currentTimeMillis() + ".zip";
            Files.move(temp, folder.resolve(name));
            HostBanner.say("Verified private backup backups/" + name + " (TLS keys excluded).");
        } finally {
            Files.deleteIfExists(temp);
        }
        List<Path> saved = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            files.filter(p -> p.getFileName().toString().matches("lazuria-[0-9]{13}\\.zip")
                    && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)).forEach(saved::add);
        }
        Collections.sort(saved);
        for (int i = 0; i < saved.size() - keep; i++) Files.delete(saved.get(i));
    }

    private void copy(Path start, ZipOutputStream zip) throws IOException {
        if (Files.isSymbolicLink(start.getParent())) throw new IOException("Linked backup source " + start);
        if (Files.notExists(start, LinkOption.NOFOLLOW_LINKS)) return;
        try (Stream<Path> paths = Files.walk(start)) {
            java.util.Iterator<Path> files = paths.iterator();
            while (files.hasNext()) {
                Path file = files.next();
                if (Files.isSymbolicLink(file)) throw new IOException("Linked backup source " + file);
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                zip.putNextEntry(new ZipEntry(root.relativize(file).toString().replace(java.io.File.separatorChar, '/')));
                Files.copy(file, zip);
                zip.closeEntry();
            }
        }
    }

    static void verify(Path archive) throws IOException {
        boolean world = false;
        try (java.util.zip.ZipFile index = new java.util.zip.ZipFile(archive.toFile());
                ZipInputStream in = new ZipInputStream(Files.newInputStream(archive))) {
            int entries = 0;
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; entries++) {
                if (entry.getName().matches("saves/.+/level\\.dat")) world = true;
                in.closeEntry(); // read through the CRC before publishing the archive
            }
            if (!world || index.getEntry("server.properties") == null || entries != index.size()) {
                throw new IOException("Incomplete backup. Keep the existing saves and previous snapshots.");
            }
        }
    }
}
