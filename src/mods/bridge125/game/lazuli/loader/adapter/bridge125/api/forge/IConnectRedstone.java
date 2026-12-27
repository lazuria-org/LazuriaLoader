package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.world.WorldView;

/**
 * Forge 1.2.5's block that decides whether redstone wire turns to it, from the side it is asked
 * ({@code api/era/Blocks.connects}).
 */
public interface IConnectRedstone {
    boolean canConnectRedstone(WorldView world, int x, int y, int z, int side);
}
