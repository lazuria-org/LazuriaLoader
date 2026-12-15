package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.tool.worldkit.StandIns;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.entity.Entities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * The world edits a layout is made of. Every edit that runs mod code (placing a block, using an item,
 * spawning an entity) is caught: a failure is recorded in {@link #failures} and leaves the spot empty,
 * so one broken block or entity never stops the build. Entities and block entities are also made to
 * save once, so none that cannot be saved stays to break the world's save.
 */
final class Site {
    static final int AIR = 0;
    static final int STONE = 1;
    static final int GRASS = 2;
    static final int DIRT = 3;
    static final int PLANKS = 5;
    static final int GLASS = 20;
    static final int DOUBLE_SLAB = 43;
    static final int OBSIDIAN = 49;
    static final int SIGN = 63;
    static final int WALL_SIGN = 68;
    static final int FENCE = 85;
    static final int NETHERRACK = 87;
    static final int GLOWSTONE = 89;
    /** Ticks an entity runs right after spawning; one that throws in them is removed. */
    private static final int PROBE_TICKS = 3;
    final Minecraft mc;
    final World world;
    final List<String> failures = new ArrayList<>();
    /** The entity {@link #spawn} made last. */
    private Entity spawned;

    Site(Minecraft mc) {
        this.mc = mc;
        this.world = mc.world;
    }

    /**
     * The chunk at chunk coordinates, loaded through the world's chunk cache itself. A dedicated host
     * answers a chunk no guest holds with its empty chunk, where every write is lost (rule
     * {@code chunks.residency}); a chunk the cache loaded reads and writes as in single player, which
     * loads any chunk asked for.
     */
    WorldChunk chunk(int chunkX, int chunkZ) {
        return world.getChunkSource().loadChunk(chunkX, chunkZ);
    }

    /**
     * Sets a block; {@code quiet} skips neighbour updates. False (and a failure line) when it throws.
     * The chunk is loaded first: the world ignores edits to a chunk its cache has dropped.
     */
    boolean set(int x, int y, int z, int id, int meta, boolean quiet, String what) {
        chunk(x >> 4, z >> 4);
        try {
            if (quiet) {
                world.setBlockWithMetadataQuietly(x, y, z, id, meta);
            } else {
                world.setBlockWithMetadata(x, y, z, id, meta);
            }
            return true;
        } catch (RuntimeException | LinkageError error) {
            fail(what, x, y, z, error);
            clear(x, y, z);
            return false;
        }
    }

    void clear(int x, int y, int z) {
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                world.setBlockWithMetadataQuietly(x, y, z, AIR, 0);
                return;
            } catch (RuntimeException | LinkageError error) {
                failures.add("clear " + x + " " + y + " " + z + ": " + error);
                // a broken block entity (Forestry's engine of an unknown kind) throws as its block goes: drop it first
                world.removeBlockEntity(x, y, z);
            }
        }
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, int id, int meta) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
                    set(x, y, z, id, meta, true, "fill");
                }
            }
        }
    }

    /** A standing sign (rotation {@code 0..15}, 0 facing +z) with up to four lines of 15 characters. */
    void sign(int x, int y, int z, int rotation, String... lines) {
        text(x, y, z, SIGN, rotation & 15, lines);
    }

    /** A sign of block {@code id} (standing or wall) with metadata {@code meta} and up to four lines. */
    void text(int x, int y, int z, int id, int meta, String... lines) {
        if (!set(x, y, z, id, meta, true, "sign")) {
            return;
        }
        BlockEntity be = world.getBlockEntity(x, y, z);
        if (be instanceof SignBlockEntity) {
            for (int i = 0; i < 4; i++) {
                String line = i < lines.length && lines[i] != null ? lines[i] : "";
                ((SignBlockEntity) be).lines[i] = line.length() > 15 ? line.substring(0, 15) : line;
            }
        }
    }

    /**
     * Uses an item on the block below {@code (x, y, z)}'s top face, as the player would, facing
     * {@code yaw}; true when that changed the spot.
     */
    boolean use(int x, int y, int z, int item, int damage, float yaw, String what) {
        return use(x, y, z, item, damage, yaw, false, what);
    }

    /**
     * Uses an item on the block below a spot; {@code above}: from a player standing over the spot, a block
     * and a half up, looking straight down, so a ray from its eyes meets that top face whether a mod counts
     * the eyes at the player's position or eye height above it (a placement that reads the player's own
     * ray, as StationAPI slabs do, finds no face from the street side).
     */
    boolean use(int x, int y, int z, int item, int damage, float yaw, boolean above, String what) {
        if (item <= 0 || item >= Item.BY_ID.length || Item.BY_ID[item] == null) {
            failures.add(what + " at " + x + " " + y + " " + z + ": no item " + item);
            return false;
        }
        chunk(x >> 4, z >> 4);
        int before = world.getBlock(x, y, z);
        try {
            if (above) {
                mc.player.setPositionAndAngles(x + 0.5, y + 1.5 + 1.62, z + 0.5, yaw, 90F);
            } else {
                mc.player.setPositionAndAngles(x + 0.5, y + 1.62, z - 2.5, yaw, 30F);
            }
            ItemStack stack = new ItemStack(item, 1, damage);
            stack.useOn(mc.player, world, x, y - 1, z, 1);
        } catch (RuntimeException | LinkageError error) {
            fail(what, x, y, z, error);
            clear(x, y, z);
            return false;
        }
        return world.getBlock(x, y, z) != before;
    }

    /** Fills slots of the block entity at a spot; the number of stacks put. */
    int put(int x, int y, int z, int slot, int item, int damage, int count) {
        chunk(x >> 4, z >> 4);
        BlockEntity be = world.getBlockEntity(x, y, z);
        if (!(be instanceof Inventory) || item <= 0 || item >= Item.BY_ID.length || Item.BY_ID[item] == null) {
            return 0;
        }
        Inventory inv = (Inventory) be;
        try {
            if (slot >= inv.getSize()) {
                return 0;
            }
            inv.setItem(slot, new ItemStack(item, Math.min(count, Item.BY_ID[item].getMaxStackSize()), damage));
            inv.markDirty();
            return 1;
        } catch (RuntimeException | LinkageError error) {
            fail("put " + item, x, y, z, error);
            return 0;
        }
    }

    /**
     * Spawns an entity by key at a spot and ticks it {@link #PROBE_TICKS} times, then {@code still} more
     * in which it must neither go nor move off on its own (a projectile does); one that throws on
     * creation, in a tick or on saving is removed. Returns {@code spawned}, or what went wrong.
     */
    String spawn(String key, double x, double y, double z, float yaw, int still) {
        Entity e;
        try {
            e = Entities.createSilently(key, world);
            if (e == null) {
                return "no-entity";
            }
            if (standIn(e.getClass())) {
                failures.add("spawn " + key + ": a stand-in, drawn at the camera, not where it stands");
                return "stand-in";
            }
            y += e.eyeHeight; // its box's foot on the spot, as a minecart's item sets it
            e.setPositionAndAngles(x, y, z, yaw, 0F);
            world.addEntity(e);
            spawned = e;
        } catch (RuntimeException | LinkageError error) {
            failures.add("spawn " + key + ": " + error);
            return "spawn-throws " + error.getClass().getSimpleName();
        }
        try {
            for (int i = 0; i < PROBE_TICKS + still && !e.removed; i++) {
                e.tick();
            }
        } catch (RuntimeException | LinkageError error) {
            drop(e);
            failures.add("tick " + key + ": " + error);
            return "tick-throws " + error.getClass().getSimpleName();
        }
        try {
            e.writeNbt(new NbtCompound());
        } catch (RuntimeException | LinkageError error) {
            drop(e);
            failures.add("save " + key + ": " + error);
            return "save-throws " + error.getClass().getSimpleName();
        }
        if (!e.removed && still > 0 && (Math.abs(e.x - x) + Math.abs(e.y - y) + Math.abs(e.z - z)) > 0.3) {
            drop(e);
            return "moves-off";
        }
        return e.removed ? "removed-on-tick" : "spawned";
    }

    /** True when the game would draw an entity of this type at the camera, not where it stands ({@link StandIns}). */
    static boolean standIn(Class<?> type) {
        EntityRenderer renderer = EntityRenderDispatcher.INSTANCE.getRenderer(type);
        return renderer != null && StandIns.drawnAwayFromItsPlace(renderer.getClass(), Entity.class);
    }

    /**
     * Whether the entity {@link #spawn} last made, a mob, lives through {@code ticks} more ticks without
     * losing health (a fish on dry land does not); one that does not is removed.
     */
    boolean thrives(int ticks) {
        Entity e = spawned;
        if (!(e instanceof MobEntity)) {
            return e != null && !e.removed;
        }
        int health = ((MobEntity) e).health;
        try {
            for (int i = 0; i < ticks && !e.removed; i++) {
                e.tick();
            }
        } catch (RuntimeException | LinkageError error) {
            failures.add("tick " + e.getClass().getName() + ": " + error);
        }
        if (!e.removed && ((MobEntity) e).health >= health) {
            return true;
        }
        drop(e);
        return false;
    }

    /** Removes an entity even when its class overrides removal (the flag the world checks is set directly). */
    private void drop(Entity e) {
        try {
            e.remove();
        } catch (RuntimeException | LinkageError error) {
            failures.add("remove " + e.getClass().getName() + ": " + error);
        }
        e.removed = true;
    }

    /**
     * Whether the block entity at a spot ticks once and then saves (in that order, as the world first
 * meets a new one); one that throws would stop every later world save, so
     * the block is removed and the failure recorded. A block of a block-entity class left without one
     * (placed in a way the mod never places it) is removed too: its renderer or tick may assume it.
     */
    boolean blockEntitySaves(int x, int y, int z, String what) {
        int id = world.getBlock(x, y, z);
        boolean needs = id > 0 && id < Block.BY_ID.length && Block.BY_ID[id] instanceof BlockWithBlockEntity;
        BlockEntity be;
        try {
            be = world.getBlockEntity(x, y, z);
        } catch (RuntimeException | LinkageError error) {
            fail(what + " block entity lookup", x, y, z, error);
            clear(x, y, z);
            return false;
        }
        if (be == null) {
            if (needs && BlockEntityMetas.makes(Block.BY_ID[id], world.getBlockMetadata(x, y, z))) {
                failures.add(what + " at " + x + " " + y + " " + z + ": no block entity after placement; removed");
                clear(x, y, z);
                return false;
            }
            return true;
        }
        try {
            be.tick();
            be.writeNbt(new NbtCompound());
            return true;
        } catch (RuntimeException | LinkageError error) {
            fail(what + " block entity", x, y, z, error);
            world.removeBlockEntity(x, y, z);
            clear(x, y, z);
            return false;
        }
    }

    boolean isLiquid(int x, int y, int z) {
        int id = world.getBlock(x, y, z);
        return id > 0 && id < Block.BY_ID.length && Block.BY_ID[id] != null && Block.BY_ID[id].material.isLiquid();
    }

    private void fail(String what, int x, int y, int z, Throwable error) {
        failures.add(what + " at " + x + " " + y + " " + z + ": " + error);
    }
}
