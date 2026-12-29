package lazuria.mods.bridge125.api.era;

import java.util.Map;
import java.util.WeakHashMap;
import lazuria.mods.bridge125.api.forge.IDestroyToolHandler;
import lazuria.mods.bridge125.api.forge.IHighlightHandler;
import lazuria.mods.bridge125.api.forge.ISaveEventHandler;
import lazuria.mods.bridge125.api.forge.MinecraftForge;
import lazuria.mods.bridge125.api.forge.MinecraftForgeClient;
import lazuria.hooks.b173.Access;
import net.minecraft.client.render.world.WorldRenderer;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.HitResult;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Where Forge 1.2.5's patched game code tells the handlers mods register with {@code MinecraftForge},
 * Beta's code calls here while 1.2.5 mods are installed (the loader's {@code HandlerSites}).
 */
public final class ForgeEvents {
    private ForgeEvents() {
    }

    /**
     * An empty bucket's use, before Beta's own: the block the player looks at (liquids too, as the
     * bucket looks) goes to the bucket handlers, and a full bucket one answers ends the use.
     */
    public static ItemStack bucket(Item bucket, ItemStack stack, World world, PlayerEntity player) {
        if (bucket != Item.BUCKET) {
            return null;
        }
        HitResult hit = Items.useTarget(bucket, world, player, true);
        if (hit == null || hit.type != net.minecraft.world.HitResult__Type.BLOCK) {
            return null;
        }
        return MinecraftForge.fillCustomBucket(world, hit.x, hit.y, hit.z);
    }

    /**
     * A player touching an item ({@code ItemEntity.onPlayerCollision}): once the item may be picked up and
     * the world is not a network copy, the pickup handlers decide whether Beta's pickup goes on. A handler that
     * takes the pickup (Forestry's backpack, which moves the stack into itself) ends it as Forge 1.2.5's
     * {@code EntityItem} does: the mods are told, the pop sounds, the player picks the item up, and an item left
     * with an empty stack is gone. Before, the emptied item stayed on the ground.
     */
    public static boolean pickup(net.minecraft.entity.ItemEntity item, PlayerEntity player) {
        if (item.pickUpDelay != 0 || item.world.isMultiplayer) {
            return true;
        }
        int count = item.item.size;
        if (lazuria.mods.bridge125.api.forge.ForgeHooks.onItemPickup(player, item)) {
            return true;
        }
        pickedUp(item, player);
        item.world.playSound(item, "random.pop", 0.2F, ((item.random.nextFloat() - item.random.nextFloat()) * 0.7F
                + 1.0F) * 2.0F);
        player.pickUp(item, count);
        if (item.item.size <= 0) {
            item.remove();
        }
        return false;
    }

    /** Beta's pickup of {@code item} went through: each mod's ModLoader {@code onItemPickup}, in load order. */
    public static void pickedUp(net.minecraft.entity.ItemEntity item, PlayerEntity player) {
        lazuria.mods.bridge125.api.Callbacks.pickedUp(player, item.item);
    }

    /** The stack leaving the hand, from {@link #toolDestroying} to {@link #toolDestroyed}. */
    private static ItemStack leaving;

    /** A used up tool is about to leave the player's hand ({@code clearItemInHand}). */
    public static void toolDestroying(PlayerEntity player) {
        leaving = player.inventory.getSelectedItem();
    }

    /** The tool left the hand: the destroy tool handlers are told, in registration order. */
    public static void toolDestroyed(PlayerEntity player) {
        ItemStack stack = leaving;
        leaving = null;
        if (stack != null) {
            for (IDestroyToolHandler handler : MinecraftForge.destroyToolHandlers()) {
                handler.onDestroyCurrentItem(player, stack);
            }
        }
    }

    /** Whether a highlight handler drew this frame's highlight, so Beta's outline is skipped too. */
    private static boolean highlighted;

    /**
     * Beta's mining progress of the block looked at, unless a Forge highlight handler draws the
     * highlight; asked once a frame, as Forge asks, and remembered for {@link #outline}.
     */
    public static void miningProgress(WorldRenderer renderer, PlayerEntity player, HitResult hit, int mode,
            ItemStack held, float partial) {
        highlighted = false;
        for (IHighlightHandler handler : MinecraftForgeClient.highlightHandlers()) {
            if (handler.onBlockHighlight(renderer, player, hit, mode, held, partial)) {
                highlighted = true;
                return;
            }
        }
        renderer.renderMiningProgress(player, hit, mode, held, partial);
    }

    /** Beta's outline of the block looked at, unless a highlight handler drew this frame's. */
    public static void outline(WorldRenderer renderer, PlayerEntity player, HitResult hit, int mode,
            ItemStack held, float partial) {
        if (!highlighted) {
            renderer.renderBlockOutline(player, hit, mode, held, partial);
        }
    }

    /** The worlds the save handlers were told of, so each is loaded once. */
    private static final Map<World, Boolean> LOADED = new WeakHashMap<>();

    /**
     * {@code client.world-set}: a world the client starts playing in has loaded, as Forge tells the
     * save handlers when a world is built (single player sets each world it builds).
     */
    public static void worldSet(Object world) {
        lazuria.mods.bridge125.api.era.worlds.LeftWorlds.entered(world);
        if (world == null) {
            return;
        }
        synchronized (LOADED) {
            if (LOADED.put((World) world, Boolean.TRUE) != null) {
                return;
            }
        }
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onWorldLoad((World) world);
        }
        lazuria.mods.bridge125.api.fml.common.FMLCommonHandler.instance().worldLoaded(world);
    }

    /** A respawn retires a player without closing the guest's connection or clearing its held keys. */
    public static void playerLeft(Object player) {
        lazuria.mods.bridge125.api.era.worlds.LeftWorlds.leftBy(player);
    }

    /** {@code hosting.world-left}: a host let a dimension go. */
    public static void worldLeft(Object world) {
        lazuria.mods.bridge125.api.era.worlds.LeftWorlds.left(world);
    }

    /**
     * {@code world.saved}: the world has saved. Beta tells a guest's world to save too as the guest leaves, and it has
     * no folder: Ender Storage, whose chest the guest had used, found no file, and the error kept the guest from leaving
     * and from joining any world again (rule {@code guest.nothing-saved}).
     */
    public static void worldSaved(Object world) {
        if (world instanceof net.minecraft.client.world.MultiplayerWorld) {
            return;
        }
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onWorldSave((World) world);
        }
    }

    /** {@code world.chunk-loaded}: a chunk joins its world. */
    public static void chunkLoaded(Object chunk) {
        World world = (World) Access.chunk_world(chunk);
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onChunkLoad(world, (WorldChunk) chunk);
        }
    }

    /**
     * A dispenser's choice of the stack it throws ({@code DispenserBlock.dispense}, {@code CallSites}): each
     * mod's ModLoader {@code dispenseEntity} is asked first, from the place and toward the side Beta throws
     * from. When one threw the stack itself, the dispenser smokes as after a throw and throws nothing; Beta
     * then clicks as an empty dispenser does, where ModLoader's is silent.
     */
    public static net.minecraft.item.ItemStack dispense(net.minecraft.block.entity.DispenserBlockEntity dispenser,
            World world, int x, int y, int z) {
        net.minecraft.item.ItemStack stack = dispenser.pickNonEmptySlot();
        if (stack == null) {
            return null;
        }
        int facing = world.getBlockMetadata(x, y, z);
        int dx = facing == 5 ? 1 : facing == 4 || facing < 2 ? -1 : 0;
        int dz = facing == 3 ? 1 : facing == 2 ? -1 : 0;
        for (lazuria.mods.bridge125.api.BaseMod mod : lazuria.mods.bridge125.api.ModLoader
                .getLoadedMods()) {
            if (mod.dispenseEntity(world, x + dx * 0.6 + 0.5, y + 0.5, z + dz * 0.6 + 0.5, dx, dz, stack)) {
                world.doEvent(2000, x, y, z, dx + 1 + (dz + 1) * 3);
                return null;
            }
        }
        return stack;
    }

    /** {@code WorldChunk.unload}: a chunk leaves its world; each of its block entities is told first, as Forge tells them. */
    public static void chunkUnloaded(WorldChunk chunk) {
        World world = (World) Access.chunk_world(chunk);
        for (Object entity : new java.util.ArrayList<Object>(chunk.blockEntities.values())) {
            BlockEntities.chunkUnload((net.minecraft.block.entity.BlockEntity) entity);
        }
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onChunkUnload(world, chunk);
        }
    }

    /** What a chunk's unload goes over ({@code HandlerSites}): its block entities as they are now, whatever leaves meanwhile. */
    public static java.util.Collection<?> unloading(java.util.Collection<?> blockEntities) {
        return new java.util.ArrayList<Object>(blockEntities);
    }

    /** {@code AlphaChunkStorage.saveChunkToNbt}: the chunk's compound is written. */
    public static void chunkSaved(WorldChunk chunk, World world, NbtCompound data) {
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onChunkSaveData(world, chunk, data);
        }
    }

    /** {@code AlphaChunkStorage.loadChunkFromNbt}: a chunk was read from its compound. */
    public static void chunkRead(WorldChunk chunk, World world, NbtCompound data) {
        for (ISaveEventHandler handler : MinecraftForge.saveHandlers()) {
            handler.onChunkLoadData(world, chunk, data);
        }
    }
}
