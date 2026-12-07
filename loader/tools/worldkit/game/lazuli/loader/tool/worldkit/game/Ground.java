package lazuli.loader.tool.worldkit.game;

import net.minecraft.block.Block;
import net.minecraft.world.chunk.WorldChunk;

/**
 * The flat base: every chunk of the square (and a ring around it) is loaded first ({@link #load}),
 * and the world ticks a while, so terrain decoration, including any a mod defers to later ticks, is
 * done before anything is built; then a square of grass at {@code floor} with dirt and stone under it and nothing above,
 * caves and water under the surface filled down to {@code floor - 12}. Edits skip neighbour updates
 * so water and sand at the edges stay put; each chunk's height map and sky light are then recomputed
 * by the chunk's own code. Roads are double slabs in the floor, lit from below.
 */
final class Ground {
    private Ground() {
    }

    /** Loads every chunk of the square and a two-chunk ring, so their decoration runs now. */
    static void load(Site site, int cx, int cz, int radius) {
        for (int x = ((cx - radius) >> 4) - 2; x <= ((cx + radius) >> 4) + 2; x++) {
            for (int z = ((cz - radius) >> 4) - 2; z <= ((cz + radius) >> 4) + 2; z++) {
                site.world.getChunk(x, z);
            }
        }
    }

    /**
     * Flattens chunk by chunk ({@code lights}: a glowstone in the floor every that many blocks each
     * way, so the dark ground between lots spawns no hostile mobs at night; 0 for none): each chunk is fetched, levelled and relit before the next, so a chunk
     * cache that evicts chunks while many are touched never sees a half-levelled one. The square is
     * levelled twice: fetching a chunk can still set off decoration (a mod's trees) that lands in
     * columns already levelled, and the second pass takes it off again.
     */
    static void flatten(Site site, int cx, int cz, int radius, int floor, int top, int lights) {
        for (int pass = 0; pass < 2; pass++) {
            flattenOnce(site, cx, cz, radius, floor, top, lights);
        }
    }

    private static void flattenOnce(Site site, int cx, int cz, int radius, int floor, int top, int lights) {
        for (int chunkX = (cx - radius) >> 4; chunkX <= (cx + radius) >> 4; chunkX++) {
            for (int chunkZ = (cz - radius) >> 4; chunkZ <= (cz + radius) >> 4; chunkZ++) {
                WorldChunk chunk = site.world.getChunk(chunkX, chunkZ);
                for (int x = Math.max(cx - radius, chunkX * 16); x <= Math.min(cx + radius, chunkX * 16 + 15); x++) {
                    for (int z = Math.max(cz - radius, chunkZ * 16); z <= Math.min(cz + radius, chunkZ * 16 + 15); z++) {
                        column(site, x, z, floor, top);
                        if (lights > 0 && Math.floorMod(x - cx, lights) == 0 && Math.floorMod(z - cz, lights) == 0) {
                            site.set(x, floor, z, Site.GLOWSTONE, 0, true, "floor light");
                        }
                    }
                }
                chunk.populateHeightMap();
                chunk.markDirty();
            }
        }
    }

    private static void column(Site site, int x, int z, int floor, int top) {
        for (int y = top; y > floor; y--) {
            if (site.world.getBlock(x, y, z) != Site.AIR) {
                site.set(x, y, z, Site.AIR, 0, true, "flatten");
            }
        }
        site.set(x, floor, z, Site.GRASS, 0, true, "flatten");
        for (int y = floor - 1; y >= floor - 12; y--) {
            int id = site.world.getBlock(x, y, z);
            boolean solid = id > 0 && id < Block.BY_ID.length && Block.BY_ID[id] != null
                    && Block.BY_ID[id].material.isSolid() && !Block.BY_ID[id].material.isLiquid();
            if (y >= floor - 3) {
                site.set(x, y, z, Site.DIRT, 0, true, "flatten");
            } else if (!solid) {
                site.set(x, y, z, Site.STONE, 0, true, "flatten");
            }
        }
    }

    /** Recomputes height maps and sky light of every chunk in the square. */
    static void relight(Site site, int cx, int cz, int radius) {
        for (int x = (cx - radius) >> 4; x <= (cx + radius) >> 4; x++) {
            for (int z = (cz - radius) >> 4; z <= (cz + radius) >> 4; z++) {
                WorldChunk chunk = site.world.getChunk(x, z);
                chunk.populateHeightMap();
                chunk.markDirty();
            }
        }
    }

    /** A road from {@code (xa, za)} to {@code (xb, zb)} (inclusive) in the floor, a glowstone light every 6 blocks on its centre line. */
    static void road(Site site, int xa, int za, int xb, int zb, int floor) {
        int x0 = Math.min(xa, xb);
        int x1 = Math.max(xa, xb);
        int z0 = Math.min(za, zb);
        int z1 = Math.max(za, zb);
        site.fill(x0, floor, z0, x1, floor, z1, Site.DOUBLE_SLAB, 0);
        boolean alongX = x1 - x0 >= z1 - z0;
        int length = alongX ? x1 - x0 : z1 - z0;
        for (int i = 3; i < length; i += 6) {
            int x = alongX ? x0 + i : (x0 + x1) / 2;
            int z = alongX ? (z0 + z1) / 2 : z0 + i;
            site.set(x, floor, z, Site.GLOWSTONE, 0, true, "road light");
        }
    }

    static void lamp(Site site, int x, int y, int z) {
        site.set(x, y, z, Site.FENCE, 0, true, "lamp");
        site.set(x, y + 1, z, Site.FENCE, 0, true, "lamp");
        site.set(x, y + 2, z, Site.GLOWSTONE, 0, false, "lamp");
    }

    /** The hub: a plaza of {@code size} with a lamp at each corner and a sign post per line group. */
    static void hub(Site site, int cx, int cz, int floor, int size, String[][] signs) {
        int h = size / 2;
        site.fill(cx - h, floor, cz - h, cx + h, floor, cz + h, Site.DOUBLE_SLAB, 0);
        lamp(site, cx - h, floor + 1, cz - h);
        lamp(site, cx + h, floor + 1, cz - h);
        lamp(site, cx - h, floor + 1, cz + h);
        lamp(site, cx + h, floor + 1, cz + h);
        for (int i = 0; i < signs.length; i++) {
            int x = cx - signs.length + 1 + 2 * i;
            site.sign(x, floor + 1, cz - 3, 0, signs[i]);
        }
    }
}
