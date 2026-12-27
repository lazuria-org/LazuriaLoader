package lazuli.loader.adapter.bridge125.api.forge;

import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Forge 1.2.5's chunk load handler: the interface. Beta keeps the chunks near its players loaded and asks no
 * handler, so a mod's chunk loader (Railcraft's anchor cart) keeps no other chunk loaded.
 */
public interface IChunkLoadHandler {
    void addActiveChunks(World world, Set<?> chunks);

    boolean canUnloadChunk(WorldChunk chunk);

    boolean canUpdateEntity(Entity entity);
}
