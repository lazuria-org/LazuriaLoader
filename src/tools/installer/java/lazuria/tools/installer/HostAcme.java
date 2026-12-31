package lazuria.tools.installer;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.zip.ZipFile;

/** Explicit one-time server installation. This command neither starts the game nor accepts subscriber terms. */
final class HostAcme {
    private static final String URL_BASE = "https://github.com/go-acme/lego/releases/download/v5.10.3/lego_v5.10.3_";
    private static final String WINDOWS = "05a5433f6d64b1d8998e9cea2a18c78cbae1741a08ff3e2be4c34d33d88883d3";
    private static final String LINUX = "7cc659e72831edb002a772269b8c23eddb258f620ab2b3406bda52ea3223aa24";

    private HostAcme() { }

    static void install(Path dir, boolean standalone) throws IOException, InterruptedException {
        boolean windows = HostJava.windows();
        String arch = System.getProperty("os.arch", "");
        if (!("amd64".equals(arch) || "x86_64".equals(arch))
                || !(windows || "linux".equals(System.getProperty("os.name", "").toLowerCase(Locale.ROOT)))) {
            throw new IOException("ACME setup supports Linux and Windows x64");
        }
        Path auth = dir.resolve("auth");
        if (Files.notExists(auth)) Files.createDirectory(auth);
        if (!Files.isDirectory(auth, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Use a private auth directory");
        Path target = auth.resolve(windows ? "lego.exe" : "lego");
        if (Files.notExists(target, LinkOption.NOFOLLOW_LINKS)) {
            Path work = Files.createTempDirectory(auth, "lego-setup-");
            Path archive = work.resolve("archive");
            Path binary = work.resolve("binary");
            try {
                HostBanner.say("Downloading the official lego 5.10.3 release for this server.");
                URLConnection download = new URL(URL_BASE + (windows ? "windows_amd64.zip" : "linux_amd64.tar.gz")).openConnection();
                download.setConnectTimeout(15000);
                download.setReadTimeout(60000);
                try (InputStream stream = download.getInputStream()) {
                    Files.copy(stream, archive);
                }
                if (Files.size(archive) > 20000000 || !(windows ? WINDOWS : LINUX)
                        .equals(ArchiveWriter.sha256Hex(Files.readAllBytes(archive)))) {
                    throw new IOException("Unexpected ACME release checksum");
                }
                if (windows) {
                    try (ZipFile zip = new ZipFile(archive.toFile());
                            InputStream input = zip.getInputStream(zip.getEntry("lego.exe"))) {
                        Files.copy(input, binary);
                    }
                } else {
                    Process tar = new ProcessBuilder("/usr/bin/tar", "-xOzf", archive.toString(), "lego")
                            .redirectOutput(binary.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
                    if (tar.waitFor() != 0 || !binary.toFile().setExecutable(true, true)) {
                        throw new IOException("Cannot install the ACME client");
                    }
                }
                Files.move(binary, target);
            } finally {
                Files.deleteIfExists(binary);
                Files.deleteIfExists(archive);
                Files.deleteIfExists(work);
            }
        } else {
            HostBanner.say("Preserving existing " + target.getFileName() + ". The host checks its SHA-256 before use.");
        }
        Path sample = auth.resolve("acme.properties.example");
        if (Files.notExists(sample)) {
            Files.write(sample, ArchiveWriter.utf8("# Copy to auth/acme.properties after reviewing the subscriber agreement.\n"
                    + "# https://letsencrypt.org/repository/\naddress=game.example.org\nemail=admin@example.org\n"
                    + "# Forward public TCP 80 to this port.\nhttp_port=8080\naccept_tos=false\n"), StandardOpenOption.CREATE_NEW);
        }
        if (standalone) HostBanner.say("Review auth/acme.properties.example. No certificate has been requested.");
    }
}
