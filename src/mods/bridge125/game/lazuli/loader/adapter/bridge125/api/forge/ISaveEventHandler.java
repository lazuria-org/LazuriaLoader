package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Forge 1.2.5's save event handler: told when a world loads and saves, and when a chunk loads,
 * unloads, and is written to or read from its saved compound ({@code api/era/ForgeEvents}).
 */
public interface ISaveEventHandler {
    void onWorldLoad(World world);

    void onWorldSave(World world);

    void onChunkLoad(World world, WorldChunk chunk);

    void onChunkUnload(World world, WorldChunk chunk);

    void onChunkSaveData(World world, WorldChunk chunk, NbtCompound data);

    void onChunkLoadData(World world, WorldChunk chunk, NbtCompound data);
}
