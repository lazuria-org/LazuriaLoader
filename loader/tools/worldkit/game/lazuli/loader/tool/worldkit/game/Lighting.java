package lazuli.loader.tool.worldkit.game;

import net.minecraft.block.Block;

/**
 * Block light over the layout's square, from a little below the floor to {@code up} above it,
 * computed the way the game spreads it (a source's level, one less per step, more through a block that
 * dims light) from the blocks in the world, without sky light: it is what is left at night. Hostile
 * mobs spawn on a cell that stands on a solid block, with two non-solid blocks for the body, at block
 * light 7 or less; {@link #dark} finds such cells. {@link #raise} updates the light after blocks that
 * only add light (a new source, a clearer block) were placed.
 */
final class Lighting {
    final int x0;
    final int z0;
    final int y0;
    final int width;
    final int height;
    private final Site site;
    final byte[] light;
    private final byte[] opacity;
    private final boolean[] solid;
    private final boolean[] blocks;
    private int[] queue = new int[1 << 16];

    Lighting(Site site, Guard guard, int up) {
        this.site = site;
        this.x0 = guard.cx - guard.radius;
        this.z0 = guard.cz - guard.radius;
        this.y0 = guard.floor - 2;
        this.width = 2 * guard.radius + 1;
        this.height = up + 3;
        int n = width * width * height;
        this.light = new byte[n];
        this.opacity = new byte[n];
        this.solid = new boolean[n];
        this.blocks = new boolean[n];
        int head = 0;
        for (int y = y0; y < y0 + height; y++) {
            for (int z = z0; z < z0 + width; z++) {
                for (int x = x0; x < x0 + width; x++) {
                    int i = index(x, y, z);
                    read(x, y, z, i);
                    int emit = emits(site.world.getBlock(x, y, z));
                    if (emit > 0) {
                        light[i] = (byte) emit;
                        head = push(head, i);
                    }
                }
            }
        }
        spread(head);
    }

    private void read(int x, int y, int z, int i) {
        int id = site.world.getBlock(x, y, z);
        int o = id > 0 && id < Block.OPACITIES.length ? Block.OPACITIES[id] : 0;
        opacity[i] = (byte) Math.max(1, Math.min(15, o));
        solid[i] = site.world.isSolidBlock(x, y, z);
        blocks[i] = id != 0 && (id >= Block.BY_ID.length || Block.BY_ID[id] == null || Block.BY_ID[id].material.blocksMovement());
    }

    private static int emits(int id) {
        return id > 0 && id < Block.LIGHT.length ? Block.LIGHT[id] : 0;
    }

    int index(int x, int y, int z) {
        return ((y - y0) * width + (z - z0)) * width + (x - x0);
    }

    boolean contains(int x, int y, int z) {
        return x >= x0 && x < x0 + width && z >= z0 && z < z0 + width && y >= y0 && y < y0 + height;
    }

    int at(int x, int y, int z) {
        return contains(x, y, z) ? light[index(x, y, z)] : 0;
    }

    /**
     * A hostile mob could spawn here: a solid block below, and room for its body (nothing that blocks
     * movement in this cell or the one above, no liquid).
     */
    boolean spawnable(int x, int y, int z) {
        if (!contains(x, y - 1, z) || !contains(x, y, z)) {
            return false;
        }
        boolean head = contains(x, y + 1, z) && (solid[index(x, y + 1, z)] || blocks[index(x, y + 1, z)]);
        int i = index(x, y, z);
        return solid[index(x, y - 1, z)] && !solid[i] && !blocks[i] && !head && !site.isLiquid(x, y, z);
    }

    boolean dark(int x, int y, int z, int min) {
        return spawnable(x, y, z) && at(x, y, z) < min;
    }

    /** Re-reads the cells around changed blocks and spreads any light they now let through or give. */
    void raise(int... xyz) {
        int head = 0;
        for (int k = 0; k + 2 < xyz.length; k += 3) {
            for (int dy = -1; dy <= 1; dy++) {
                int x = xyz[k];
                int y = xyz[k + 1] + dy;
                int z = xyz[k + 2];
                if (!contains(x, y, z)) {
                    continue;
                }
                int i = index(x, y, z);
                read(x, y, z, i);
                int best = Math.max(light[i], emits(site.world.getBlock(x, y, z)));
                best = Math.max(best, neighbours(x, y, z) - opacity[i]);
                if (best > light[i] || dy == 0) {
                    light[i] = (byte) Math.max(light[i], best);
                    head = push(head, i);
                }
            }
        }
        spread(head);
    }

    private int neighbours(int x, int y, int z) {
        return Math.max(Math.max(at(x - 1, y, z), at(x + 1, y, z)), Math.max(Math.max(at(x, y - 1, z), at(x, y + 1, z)),
                Math.max(at(x, y, z - 1), at(x, y, z + 1))));
    }

    private int push(int head, int i) {
        if (head == queue.length) {
            queue = java.util.Arrays.copyOf(queue, queue.length * 2);
        }
        queue[head] = i;
        return head + 1;
    }

    /** Breadth-first spread from the queued cells; a cell is requeued whenever its level rises. */
    private void spread(int count) {
        int head = count;
        int tail = 0;
        int plane = width * width;
        while (tail < head) {
            int i = queue[tail++];
            int level = light[i];
            if (level <= 1) {
                continue;
            }
            int x = i % width;
            int z = i / width % width;
            int y = i / plane;
            int[] next = {x > 0 ? i - 1 : -1, x < width - 1 ? i + 1 : -1, z > 0 ? i - width : -1, z < width - 1 ? i + width : -1,
                y > 0 ? i - plane : -1, y < height - 1 ? i + plane : -1};
            for (int j : next) {
                if (j >= 0 && level - opacity[j] > light[j]) {
                    light[j] = (byte) (level - opacity[j]);
                    if (tail > queue.length / 2 && head == queue.length) {
                        System.arraycopy(queue, tail, queue, 0, head - tail);
                        head -= tail;
                        tail = 0;
                    }
                    head = push(head, j);
                }
            }
        }
    }
}
