package lazuria.mods.bridge125.api.forge;

import java.util.Set;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Forge 1.2.5's chunk load handler. A dedicated host asks it before a chunk nobody is near unloads, and as it chooses
 * the chunks to tick at random (Railcraft's world anchor and anchor cart). Beta's single player keeps the chunks near
 * its player in a small table and asks no handler: there a mod's chunk loader keeps no other chunk loaded.
 */
public interface IChunkLoadHandler {
    void addActiveChunks(World world, Set<?> chunks);

    boolean canUnloadChunk(WorldChunk chunk);

    boolean canUpdateEntity(Entity entity);
}
