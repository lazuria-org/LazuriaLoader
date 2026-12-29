package lazuria.multiplayer.modcode;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.zip.ZipFile;

/**
 * Whether a mod's class comes in one build for a client and a server, as Fabric's and StationAPI's do, or in one for each,
 * as those of Beta's ModLoader do, of which a host has the client's (rule {@code packets.guest-asks}). What the archive the
 * class came in holds tells it.
 */
public final class ModBuilds {
    private static final String ONE_BUILD = "fabric.mod.json";

    /** Asked at each packet, and answered from the archive once. */
    private static final ClassValue<Boolean> ONE = new ClassValue<Boolean>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return read(type);
        }
    };

    private ModBuilds() {
    }

    public static boolean one(Class<?> type) {
        return ONE.get(type);
    }

    private static boolean read(Class<?> type) {
        CodeSource source = type.getProtectionDomain() == null ? null : type.getProtectionDomain().getCodeSource();
        return source != null && source.getLocation() != null && one(source.getLocation());
    }

    private static boolean one(URL archive) {
        try {
            Path path = Paths.get(archive.toURI());
            if (Files.isDirectory(path)) {
                return Files.exists(path.resolve(ONE_BUILD));
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                return zip.getEntry(ONE_BUILD) != null;
            }
        } catch (IOException | URISyntaxException | RuntimeException unreadable) {
            return false;
        }
    }
}
