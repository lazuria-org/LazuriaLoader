package lazuli.loader.adapter.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import lazuli.loader.hooks.b173.Access;
import net.minecraft.item.BlockItem;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldStorage;

/**
 * 1.2.5 and Forge members of the world and its parts that Beta keeps under another shape: a
 * world's save storage, a block item's block, and Forge's sub-hit of a hit result (the part of a
 * block a ray met, which a mod's {@code collisionRayTrace} sets and its own code reads).
 */
public final class Worlds {
    /** Forge's {@code MovingObjectPosition.subHit}, -1 until a mod sets it, kept per hit result. */
    private static final Map<HitResult, Integer> SUB_HITS = new WeakHashMap<>();

    private Worlds() {
    }

    /** 1.2.5's {@code World.getSaveHandler()}: Beta's world storage. */
    public static WorldStorage storage(World world) {
        return (WorldStorage) Access.world_storage(world);
    }

    /** 1.2.5's {@code ItemBlock.getBlockID()}: the block the item places. */
    public static int block(BlockItem item) {
        return (Integer) Access.block_item_block(item);
    }

    public static int blockSuper(BlockItem item) {
        return block(item);
    }

    public static synchronized int subHit(HitResult hit) {
        Integer value = SUB_HITS.get(hit);
        return value == null ? -1 : value;
    }

    public static synchronized void subHit(HitResult hit, int value) {
        SUB_HITS.put(hit, value);
    }
}
