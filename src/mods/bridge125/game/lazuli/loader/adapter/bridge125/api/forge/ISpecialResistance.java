package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's block whose resistance to an explosion depends on its place and the explosion's
 * centre ({@code api/era/Blocks.blastResistance}).
 */
public interface ISpecialResistance {
    float getSpecialExplosionResistance(World world, int x, int y, int z, double cx, double cy, double cz,
            Entity source);
}
