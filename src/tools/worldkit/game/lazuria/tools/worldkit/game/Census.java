package lazuria.tools.worldkit.game;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.world.World;

/**
 * What the world's generator put in its chunks ({@code worldkit.census=N}): each block and metadata in the N by N chunks
 * about the world's centre, how many, and between which heights, so that a mod's ore or tree that never shows is seen.
 */
final class Census {
    private Census() {
    }

    static void write(World world, int chunks, Path file) throws IOException {
        TreeMap<Integer, int[]> found = new TreeMap<>();
        int from = -chunks / 2 * 16;
        int to = from + chunks * 16;
        for (int x = from; x < to; x++) {
            for (int z = from; z < to; z++) {
                for (int y = 0; y < 128; y++) {
                    int id = world.getBlock(x, y, z);
                    if (id != 0) {
                        int[] row = found.computeIfAbsent(id << 4 | world.getBlockMetadata(x, y, z), k -> new int[] {0, 127, 0});
                        row[0]++;
                        row[1] = Math.min(row[1], y);
                        row[2] = Math.max(row[2], y);
                    }
                }
            }
        }
        List<String> rows = new ArrayList<>();
        rows.add("id\tmetadata\tname\tcount\tlowest\thighest");
        found.forEach((key, row) -> rows.add((key >> 4) + "\t" + (key & 15) + "\t" + Survey.itemName(key >> 4, key & 15) + "\t"
                + row[0] + "\t" + row[1] + "\t" + row[2]));
        Export.write(file, rows);
    }
}
