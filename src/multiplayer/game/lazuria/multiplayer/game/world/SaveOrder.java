package lazuria.multiplayer.game.world;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lazuria.hooks.b173.Access;
import lazuria.multiplayer.rules.SaveTurns;
import net.minecraft.entity.ItemEntity;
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
    /** The items of the world as it last saved; null before its first save. */
    private Map<ItemEntity, Place> lying;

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
        items(world);
        turns.before(chunks(world), first);
        if (alone) {
            only(chunks(world), first);
        }
    }

    /**
     * Writes the next chunk that is changed; false when none is. Not one a player was about since the last save, or an
     * item came into: the player would be of an earlier moment than the chest it filled.
     */
    public boolean next(World world) {
        if (!(world.getChunkSource() instanceof ChunkCache)) {
            return false;
        }
        List<WorldChunk> chunks = chunks(world);
        WorldChunk due = null;
        for (int i = 0; due == null && i < chunks.size(); i++) {
            WorldChunk chunk = chunks.get(i);
            due = chunk.shouldSave(false) && !about.contains(ChunkView.key(chunk.chunkX, chunk.chunkZ)) && !fresh(chunk)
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

    /** Whether an item lies there that did not as the world last saved. */
    private boolean fresh(WorldChunk chunk) {
        for (List<?> section : chunk.entities) {
            for (Object each : section) {
                Place place = each instanceof ItemEntity && lying != null ? lying.get(each) : null;
                if (each instanceof ItemEntity && (place == null || place.chunk != chunk)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The world's list of chunks while a save sees a part of it alone; null else. */
    private List<WorldChunk> all;
    private Set<WorldChunk> saving;

    private void only(List<WorldChunk> chunks, java.util.Collection<WorldChunk> part) {
        all = new java.util.ArrayList<>(chunks);
        saving = SaveTurns.present(chunks, part);
        chunks.clear();
        chunks.addAll(saving);
    }

    /** The list is whole again, with what a mod loaded as the world saved. */
    private void restored(List<WorldChunk> chunks) {
        if (all != null) {
            // Normally every chunk here came from the original list. Only a load during the save needs a union.
            if (!saving.containsAll(chunks)) {
                Set<WorldChunk> now = new LinkedHashSet<>(all);
                now.addAll(chunks);
                chunks.clear();
                chunks.addAll(now);
            } else {
                chunks.clear();
                chunks.addAll(all);
            }
            saving = null;
            all = null;
        }
    }

    /**
     * A chunk an item came into or left since the last save, or whose stack there changed, is changed (rule {@code
     * saves.items}). Beta marks a chunk for a block alone and writes one for what lies in it every 30 seconds, while
     * who dropped or picked up the item is written in two: until then it was in no file, or in both.
     */
    private void items(World world) {
        Map<ItemEntity, Place> now = new IdentityHashMap<>();
        for (Object each : ((java.util.List<?>) world.entities).toArray()) {
            if (!(each instanceof ItemEntity) || !((ItemEntity) each).inChunk || ((ItemEntity) each).removed) {
                continue;
            }
            ItemEntity item = (ItemEntity) each;
            WorldChunk chunk = loaded(world, item.chunkX, item.chunkZ);
            Place before = lying == null ? null : lying.remove(item);
            if (chunk == null || item.item == null) {
                continue;
            }
            now.put(item, new Place(chunk, item.item.size));
            if (lying != null && (before == null || before.chunk != chunk || before.size != item.item.size)) {
                changed(world, chunk);
                changed(world, before == null ? null : before.chunk);
            }
        }
        if (lying != null) {
            lying.values().forEach(gone -> changed(world, gone.chunk)); // picked up, burnt, or gone with its time
        }
        lying = now;
    }

    private void changed(World world, WorldChunk chunk) {
        if (chunk != null && loaded(world, chunk.chunkX, chunk.chunkZ) == chunk) {
            chunk.dirty = true;
            first.add(chunk);
        }
    }

    /** Where an item lay as the world last saved, and how many. */
    private static final class Place {
        final WorldChunk chunk;
        final int size;

        Place(WorldChunk chunk, int size) {
            this.chunk = chunk;
            this.size = size;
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
