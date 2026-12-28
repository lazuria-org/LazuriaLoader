package lazuria.multiplayer.game.world;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.rules.SaveTurns;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkCache;
import net.minecraft.world.chunk.WorldChunk;

/**
 * In what order a host's own world writes its changed chunks (rule {@code saves.turns}, {@link SaveTurns}). Each save
 * writes every player first. What a player gave a chest or a machine, or built, is in the chunks about it, so those go
 * before all others: a host that is killed then has the player and what it touched as of the same moment.
 */
public final class SaveOrder {
    /** How far a player reaches, and a little more: it may walk off before the save. */
    private static final int REACH = 8;
    private final SaveTurns<WorldChunk> turns = new SaveTurns<>();
    /** The chunks about the players since the last save, by {@link ChunkView#key}. */
    private final Set<Long> about = new LinkedHashSet<>();
    /** Those that go first and are not written yet. */
    private final Set<WorldChunk> first = new LinkedHashSet<>();

    /** A tick of the world: where its players are. */
    public void tick(World world) {
        for (Object each : world.players) {
            PlayerEntity player = (PlayerEntity) each;
            int x = (int) Math.floor(player.x);
            int z = (int) Math.floor(player.z);
            for (int cx = x - REACH >> 4; cx <= x + REACH >> 4; cx++) {
                for (int cz = z - REACH >> 4; cz <= z + REACH >> 4; cz++) {
                    about.add(ChunkView.key(cx, cz));
                }
            }
        }
    }

    /** The world is about to save: {@code alone}, only what goes first. */
    public void before(World world, boolean alone) {
        if (!(world.getChunkSource() instanceof ChunkCache)) {
            return;
        }
        for (long key : about) {
            WorldChunk chunk = loaded(world, lazuria.multiplayer.rules.ChunkPacing.x(key),
                    lazuria.multiplayer.rules.ChunkPacing.z(key));
            if (chunk != null && chunk.dirty) {
                first.add(chunk);
            }
        }
        about.clear();
        turns.before(chunks(world), first);
        if (alone) {
            only(chunks(world), first);
        }
    }

    /**
     * Writes the next chunk that is changed; false when none is. Not one a player was about since the last save: the
     * player would be of an earlier moment than the chest it filled.
     */
    public boolean next(World world) {
        if (!(world.getChunkSource() instanceof ChunkCache)) {
            return false;
        }
        List<WorldChunk> chunks = chunks(world);
        WorldChunk due = null;
        for (int i = 0; due == null && i < chunks.size(); i++) {
            WorldChunk chunk = chunks.get(i);
            due = chunk.shouldSave(false) && !about.contains(ChunkView.key(chunk.chunkX, chunk.chunkZ))
                    ? chunk : null;
        }
        if (due == null) {
            return false;
        }
        only(chunks, java.util.Collections.singleton(due));
        world.getChunkSource().save(false, null);
        after(world);
        first.remove(due); // let go since, when it was not written
        return true;
    }

    /** The world's list of chunks while a save sees a part of it alone; null else. */
    private List<WorldChunk> all;

    private void only(List<WorldChunk> chunks, java.util.Collection<WorldChunk> part) {
        all = new java.util.ArrayList<>(chunks);
        Set<WorldChunk> there = new LinkedHashSet<>(part);
        there.retainAll(new LinkedHashSet<>(chunks));
        chunks.clear();
        chunks.addAll(there);
    }

    /** The list is whole again, with what a mod loaded as the world saved. */
    private void restored(List<WorldChunk> chunks) {
        if (all != null) {
            Set<WorldChunk> now = new LinkedHashSet<>(all);
            now.addAll(chunks);
            chunks.clear();
            chunks.addAll(now);
            all = null;
        }
    }

    /** A chunk was written. */
    public void written(Object chunk) {
        turns.written((WorldChunk) chunk);
    }

    /** The world has saved. */
    public void after(World world) {
        if (world.getChunkSource() instanceof ChunkCache) {
            restored(chunks(world));
            first.removeAll(turns.after(chunks(world)));
            first.removeIf(chunk -> !chunk.dirty || loaded(world, chunk.chunkX, chunk.chunkZ) != chunk);
        }
    }

    private static WorldChunk loaded(World world, int x, int z) {
        return world.getChunkSource().hasChunk(x, z) ? world.getChunkAt(x, z) : null;
    }

    @SuppressWarnings("unchecked")
    private static List<WorldChunk> chunks(World world) {
        return (List<WorldChunk>) Access.world_loaded_chunks((ChunkCache) world.getChunkSource());
    }
}
