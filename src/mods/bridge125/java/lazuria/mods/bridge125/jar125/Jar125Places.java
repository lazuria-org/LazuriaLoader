package lazuria.mods.bridge125.jar125;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Where the player's Minecraft 1.2.5 client JAR may be, so that a 1.2.5 mod dropped into {@code mods/} needs nothing
 * else: the game folder, the official launcher's folder, or the store of a launcher the game folder lies in. When it is
 * in none, it is fetched once from Mojang's own servers, as a launcher does for a version the player picks, and kept in
 * the game folder. Every file is checked by its SHA-1 ({@link Game125#SHA1}); the loader ships none.
 */
public final class Jar125Places {
    static final String KEPT = "versions/1.2.5/1.2.5.jar";
    private static final String STORE = "libraries/com/mojang/minecraft/1.2.5/minecraft-1.2.5-client.jar";
    private static final String[] SERVERS = {"https://piston-data.mojang.com/v1/objects/",
        "https://launcher.mojang.com/v1/objects/"};
    private static final int TIMEOUT = 15000;

    private Jar125Places() {
    }

    /** The places the JAR may be at, the game folder's first. */
    public static List<Path> all(Path gameDir, String home, String appData) {
        List<Path> out = new ArrayList<>();
        out.add(gameDir.resolve(KEPT));
        if (appData != null && !appData.isEmpty()) {
            out.add(Paths.get(appData, ".minecraft").resolve(KEPT));
        }
        out.add(Paths.get(home, ".minecraft").resolve(KEPT));
        out.add(Paths.get(home, "Library", "Application Support", "minecraft").resolve(KEPT));
        for (Path up = gameDir.toAbsolutePath().normalize().getParent(); up != null; up = up.getParent()) {
            out.add(up.resolve(STORE)); // instances/<name>/.minecraft under the launcher's folder
        }
        return out;
    }

    /** The first usable JAR of those places, else the game folder's, which says what is wrong with it. */
    static Game125 find(List<Path> places) {
        for (Path place : places) {
            if (Files.isRegularFile(place)) {
                Game125 found = Game125.read(place);
                if (found.present()) {
                    return found;
                }
            }
        }
        return Game125.read(places.get(0));
    }

    /** Fetches the JAR into the game folder; false when no server gave it. */
    static boolean fetch(Path gameDir, Consumer<String> log) {
        return fetch(gameDir, SERVERS, log);
    }

    static boolean fetch(Path gameDir, String[] servers, Consumer<String> log) {
        Path kept = gameDir.resolve(KEPT);
        for (String server : servers) {
            String from = server + Game125.SHA1 + "/client.jar";
            Path part = kept.resolveSibling("1.2.5.jar.part");
            try {
                log.accept("the 1.2.5 mods need Minecraft 1.2.5's own client.jar, which is not on this computer: fetching it"
                        + " once from Mojang (" + from + ")");
                Files.createDirectories(kept.getParent());
                URLConnection connection = new URL(from).openConnection();
                connection.setConnectTimeout(TIMEOUT);
                connection.setReadTimeout(TIMEOUT);
                try (InputStream in = connection.getInputStream()) {
                    Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
                }
                if (Game125.read(part).present()) {
                    Files.move(part, kept, StandardCopyOption.REPLACE_EXISTING);
                    log.accept("kept as " + kept);
                    return true;
                }
                log.accept("what came is not Mojang's 1.2.5 client.jar: not used");
            } catch (IOException error) {
                log.accept("not fetched: " + error);
            }
            try {
                Files.deleteIfExists(part);
            } catch (IOException left) {
                log.accept("left behind: " + left);
            }
        }
        return false;
    }
}
