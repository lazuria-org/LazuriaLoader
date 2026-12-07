package lazuli.loader.adapter.host.game;

/** A guest's contact with the blocks around it. */
final class BlockContact {
    private BlockContact() {
    }

    /**
     * The blocks a guest stands in react to it, as they do when the original server moves a
     * player (portals, webs, cactus and mods' blocks): the guest's position comes from its packets,
     * not from this player's own movement, which is where single player reaches them.
     */
    static void touch(net.minecraft.entity.Entity e) {
        int x0 = net.minecraft.util.math.MathHelper.floor(e.shape.minX + 0.001);
        int y0 = net.minecraft.util.math.MathHelper.floor(e.shape.minY + 0.001);
        int z0 = net.minecraft.util.math.MathHelper.floor(e.shape.minZ + 0.001);
        int x1 = net.minecraft.util.math.MathHelper.floor(e.shape.maxX - 0.001);
        int y1 = net.minecraft.util.math.MathHelper.floor(e.shape.maxY - 0.001);
        int z1 = net.minecraft.util.math.MathHelper.floor(e.shape.maxZ - 0.001);
        if (!e.world.isAreaLoaded(x0, y0, z0, x1, y1, z1)) {
            return;
        }
        for (int bx = x0; bx <= x1; bx++) {
            for (int by = y0; by <= y1; by++) {
                for (int bz = z0; bz <= z1; bz++) {
                    int id = e.world.getBlock(bx, by, bz);
                    if (id > 0 && id < net.minecraft.block.Block.BY_ID.length && net.minecraft.block.Block.BY_ID[id] != null) {
                        net.minecraft.block.Block.BY_ID[id].onEntityCollision(e.world, bx, by, bz, e);
                    }
                }
            }
        }
    }
}
