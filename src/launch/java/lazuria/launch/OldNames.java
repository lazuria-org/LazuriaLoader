package lazuria.launch;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Files a game folder got while the loader was called lazuli-loader, moved to the names it reads now. The one that
 * matters most is a world's {@code region/lazuli-wide}: it holds the numbers of blocks above 255, and a world opened
 * without it would lose those blocks at its next save. A new name already there wins, and the old file stays.
 */
final class OldNames {
    private static final String[][] FILES = {{"lazuli", "lazuria"},
        {"lazuli-loader-report.tsv", "lazuria-loader-report.tsv"},
        {"config/lazuli-loader.properties", "config/lazuria-loader.properties"}};
    private static final String WIDE = "lazuli-wide";
    private static final String WIDE_NOW = "lazuria-wide";

    private OldNames() {
    }

    static void move(Path gameDir) throws IOException {
        for (String[] file : FILES) {
            move(gameDir.resolve(file[0]), gameDir.resolve(file[1]));
        }
        worlds(gameDir);
        worlds(gameDir.resolve("saves"));
    }

    /** Each world folder in {@code dir}, and its dimensions, whose folders hold a {@code region} of their own. */
    private static void worlds(Path dir) throws IOException {
        for (Path world : folders(dir)) {
            if (Files.isRegularFile(world.resolve("level.dat"))) {
                move(world.resolve("region").resolve(WIDE), world.resolve("region").resolve(WIDE_NOW));
                for (Path dimension : folders(world)) {
                    move(dimension.resolve("region").resolve(WIDE), dimension.resolve("region").resolve(WIDE_NOW));
                }
            }
        }
    }

    private static java.util.List<Path> folders(Path dir) throws IOException {
        java.util.List<Path> found = new java.util.ArrayList<>();
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir, Files::isDirectory)) {
                entries.forEach(found::add);
            }
        }
        return found;
    }

    private static void move(Path old, Path now) throws IOException {
        if (Files.exists(old) && !Files.exists(now)) {
            Files.move(old, now);
            System.out.println("[lazuria-loader] " + old + " is now " + now.getFileName());
        }
    }
}
