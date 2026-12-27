package lazuria.launch;

import java.nio.file.Files;
import java.nio.file.Path;

/** Game folders from when the loader was called lazuli-loader. */
public final class OldNamesTests {
    private OldNamesTests() {
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    /** The numbers of a saved world's blocks above 255 are read under the new name, in each dimension. */
    public static void testAWorldKeepsItsWideBlocksUnderTheNewName() throws Exception {
        Path game = Files.createTempDirectory("old-names");
        String[] regions = {"saves/city/region", "saves/city/DIM-1/region", "world/region"};
        for (String region : regions) {
            Files.createDirectories(game.resolve(region).resolve("lazuli-wide"));
            Files.write(game.resolve(region).resolve("lazuli-wide/c.0.0.dat"), new byte[] {7});
        }
        Files.write(game.resolve("saves/city/level.dat"), new byte[0]);
        Files.write(game.resolve("world/level.dat"), new byte[0]);
        Files.createDirectories(game.resolve("notes/region/lazuli-wide"));
        OldNames.move(game);
        for (String region : regions) {
            check(Files.readAllBytes(game.resolve(region).resolve("lazuria-wide/c.0.0.dat"))[0] == 7, region);
        }
        check(Files.exists(game.resolve("notes/region/lazuli-wide")), "a folder that is no world is left alone");
    }

    public static void testANameAlreadyTakenWins() throws Exception {
        Path game = Files.createTempDirectory("old-names");
        Files.createDirectories(game.resolve("config"));
        Files.write(game.resolve("config/lazuli-loader.properties"), new byte[] {1});
        Files.write(game.resolve("config/lazuria-loader.properties"), new byte[] {2});
        OldNames.move(game);
        check(Files.readAllBytes(game.resolve("config/lazuria-loader.properties"))[0] == 2, "the new file stays");
        check(Files.exists(game.resolve("config/lazuli-loader.properties")), "the old one is not lost");
    }
}
