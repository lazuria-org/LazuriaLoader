package lazuria.multiplayer.game.joined;

import java.io.DataInputStream;
import java.io.IOException;
import lazuria.multiplayer.HostWire;
import lazuria.multiplayer.rules.KeptBlockEntity;
import lazuria.hooks.b173.Access;
import lazuria.api.Severity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.world.MultiplayerWorld;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

/**
 * A joined client's world belongs to the host, as the original multiplayer client's does. The
 * original client changes blocks only from the server's packets, and from its own player's actions,
 * which it predicts and resets 80 ticks later unless the server confirms them; its blocks and block
 * entities leave the rest to the server ({@code World.isMultiplayer}). Mods written for single player
 * do not: their block entities, neighbour updates and tick hooks change blocks on the guest's copy
 * too, which then fights the host's (a lamp lit on the host and unlit here every tick, a machine
 * state recomputed from neighbours the host never resends). So on a joined client a block changes
 * only from a packet, during the local player's own mining or use (the original prediction, reset as
 * the original resets it) or during a block event the host sent (pistons move their blocks on the
 * client too); every other change is refused. The host's positional sounds and its requests to
 * redraw a block arrive here too ({@link HostWire#SOUND}, {@link HostWire#REDRAW}).
 */
public final class GuestWorld {
    /**
     * Whether what the host tells of a rider is so already (rule {@code guest.mounts-once}). A Beta mod's creature takes its
     * rider in the client that clicked it too, where the game's own boats and carts wait for the host's word; and to mount
     * what one rides already is to get down.
     */
    public static boolean rides(net.minecraft.network.packet.RideEntityPacket packet) {
        net.minecraft.client.Minecraft mc = GuestSync.minecraft;
        if (!GuestSync.joined() || mc == null || !(mc.world instanceof MultiplayerWorld) || mc.player == null) {
            return false;
        }
        net.minecraft.entity.Entity rider = packet.id == mc.player.networkId ? mc.player : ((MultiplayerWorld) mc.world).getEntity(packet.id);
        return rider != null && rider.vehicle != null && rider.vehicle.networkId == packet.mountId;
    }

    /** A world just joined: storage of its own for what mods keep in files, and quick {@link lazuria.multiplayer.rules.BlockResets}. */
    static void begins(MultiplayerWorld world, java.io.File saves) {
        if (Access.world_storage(world) instanceof net.minecraft.world.storage.EmptyWorldStorage) {
            Access.world_storage_set(world, new net.minecraft.world.storage.AlphaWorldStorage(saves, "lazuria-guest-" + world.getSeed(),
                    false));
        }
        Access.world_block_resets_set(world, new lazuria.multiplayer.rules.BlockResets(
                (java.util.List<?>) Access.world_block_resets(world)));
    }

    /**
     * Set by the 1.2.5 bridge once it claims a 1.2.5 archive: a mod block entity the host's data
     * changes is then built anew from that data, as a chunk load builds it. A Forge 1.2.5 block entity
     * sets its parts up once from the world it is placed in (BuildCraft's pipe), and re-reading its
     * data in place leaves the parts that data builds without a world.
     */
    static final String REBUILD = "lazuria.host.rebuild-mod-block-entities";
    /** Depth of the local player's actions and of block events now running. */
    private static int predicting;
    /** The entity a packet of the host's is putting in the world now. */
    private static Object forcing;
    /** Depth of the host's block packets now applying. */
    private static int applying;
    private static int refused;
    private static int spawns;
    private static String firstSpawn;
    private static long lastReport;
    private static long ticks;
    private static String first;

    private GuestWorld() {
    }

    public static void predicting(boolean begin) {
        predicting = Math.max(0, predicting + (begin ? 1 : -1));
    }

    public static boolean predicting() {
        return predicting > 0;
    }

    /** True when the change must not happen: a joined world, outside a prediction. */
    public static boolean refuse(Object world, int x, int y, int z) {
        if (predicting > 0 || !GuestSync.joined() || !(world instanceof MultiplayerWorld)) {
            return false;
        }
        if (refused++ == 0) {
            MultiplayerWorld w = (MultiplayerWorld) world;
            first = w.getBlock(x, y, z) + ":" + w.getBlockMetadata(x, y, z) + " at " + x + " " + y + " " + z;
        }
        return true;
    }

    /**
     * True when a joined world must not take an entity: one its own code spawns, not the host's. The
     * host runs the same code (a player's use, an entity's tick) and sends what it spawned; the original
     * client's own code spawns nothing on a network world, but a single-player mod's code spawns on any
     * world, so the guest saw such an entity twice: its own and the host's (rule guest.entities-owned).
     * Players pass, and the host's spawns, also as the world takes one back with its chunk.
     */
    public static boolean refuseSpawn(Object world, Object entity) {
        if (!GuestSync.joined() || !(world instanceof MultiplayerWorld) || entity instanceof PlayerEntity
                || forced(world, entity)) {
            return false;
        }
        if (spawns++ == 0) {
            firstSpawn = entity.getClass().getName();
        }
        return true;
    }

    /**
     * Whether a packet of the host's puts this very entity in, or the world has it under the host's number. Its forced
     * set does not tell: a packet's entity joins it with a number of this client's own count, and the set keeps one
     * entity of a number. In a pack whose mods make entities here by the thousand that count soon runs among the host's
     * numbers, and items on the ground were refused as this client's own and never seen, at once or as their chunk came
     * back.
     */
    private static boolean forced(Object world, Object entity) {
        return entity == forcing || ((MultiplayerWorld) world).getEntity(((net.minecraft.entity.Entity) entity).networkId) == entity;
    }

    /** A packet of the host's begins to put the entity in; null: it has. */
    public static void forcing(Object entity) {
        Object put = forcing;
        forcing = entity;
        if (entity == null && put instanceof net.minecraft.entity.Entity
                && ((net.minecraft.entity.Entity) put).world instanceof MultiplayerWorld) {
            HostEntities.put((MultiplayerWorld) ((net.minecraft.entity.Entity) put).world, (net.minecraft.entity.Entity) put);
        }
    }

    public static void blockPacket(boolean begin) {
        applying = Math.max(0, applying + (begin ? 1 : -1));
    }

    /**
     * True when a block entity must not be set at a place of a joined world: the one already there
     * stays through a host's block change ({@link KeptBlockEntity}).
     */
    public static boolean keepBlockEntity(Object world, int x, int y, int z, Object incoming) {
        if (applying == 0 || !(incoming instanceof BlockEntity) || !(world instanceof MultiplayerWorld)
                || !GuestSync.joined()) {
            return false;
        }
        WorldChunk chunk = ((MultiplayerWorld) world).getChunkAt(x >> 4, z >> 4);
        Object old = chunk == null ? null : chunk.blockEntities.get(new BlockPos(x & 15, y, z & 15));
        BlockEntity existing = old instanceof BlockEntity ? (BlockEntity) old : null;
        switch (KeptBlockEntity.decide(true, existing, existing != null && existing.isRemoved(), incoming)) {
            case KEEP:
                return true;
            case REPLACE:
                unlisted((World) world, existing);
                return false;
            default:
                return false;
        }
    }

    /**
     * The host's block at the place has no block entity any more (rule {@code guest.block-entity-gone}). The original
     * client runs no block's removal in a network world, so the old block's went on ticking there, with its content;
     * 1.2.5's client takes it out as the block changes.
     */
    static void vacated(MultiplayerWorld world, int x, int y, int z) {
        WorldChunk chunk = world.getChunkAt(x >> 4, z >> 4);
        Object old = chunk == null ? null : chunk.blockEntities.remove(new BlockPos(x & 15, y, z & 15));
        if (old instanceof BlockEntity) {
            retired((BlockEntity) old, () -> unlisted(world, (BlockEntity) old));
        }
    }

    /**
     * A block entity out of the world's list at once. One only marked waits for the world's next tick, which then clears
     * its place in the chunk, whatever stands there by then: a machine set down again within the tick went with the one
     * before it, and its next look or click made an empty one the host never described.
     */
    private static void unlisted(World world, BlockEntity entity) {
        world.blockEntities.remove(entity);
        entity.markRemoved();
    }

    /** Block entity classes whose removal failed here, each logged once. */
    private static final java.util.Set<String> UNRETIRED = new java.util.HashSet<>();

    /**
     * Takes a block entity out of the guest's world, whose own code may fail at it (rule
     * {@code guest.block-entity-retired}): the host's data can replace it before its first tick here, which single
     * player never does (a Logistics pipe has no router to give up yet). The world let it go before that code runs.
     */
    static void retired(BlockEntity entity, Runnable removal) {
        try {
            removal.run();
        } catch (RuntimeException error) {
            if (UNRETIRED.add(entity.getClass().getName())) {
                GuestSync.settings.diagnostics.log(Severity.WARNING, "the removal code of "
                        + entity.getClass().getName() + " failed on this guest: " + error);
            }
        }
    }

    /** Each tick: an action that threw left no depth behind; a count of what was refused, once a minute. */
    public static void tick() {
        ticks++;
        predicting = 0;
        applying = 0;
        if ((refused > 0 || spawns > 0) && ticks - lastReport >= 1200 && GuestSync.settings != null) {
            lastReport = ticks;
            GuestSync.settings.diagnostics.log(Severity.INFO, "kept the host's world: refused " + refused
                    + " local block changes (first " + first + ") and " + spawns
                    + " local spawns (first " + firstSpawn + ") in the last minute");
            refused = 0;
            spawns = 0;
        }
    }

    /** A sound the host played at a place near this guest. */
    static void sound(MultiplayerWorld world, DataInputStream in) throws IOException {
        HostWire.Sound sound = new HostWire.Sound(in);
        world.playSound(sound.x, sound.y, sound.z, sound.name, sound.volume, sound.pitch);
    }

    /** A block the host's code asked to redraw (its block entity's state changed, not its block). */
    static void redraw(MultiplayerWorld world, DataInputStream in) throws IOException {
        int[] at = HostWire.readPlace(in);
        world.notifyRegionChanged(at[0], at[1], at[2], at[0], at[1], at[2]);
    }

    /** Whether a block entity is of the kind the host's save data names (its {@code id}). */
    static boolean sameKind(BlockEntity existing, net.minecraft.nbt.NbtCompound nbt) {
        net.minecraft.nbt.NbtCompound own = new net.minecraft.nbt.NbtCompound();
        try {
            existing.writeNbt(own);
        } catch (RuntimeException error) {
            return true; // a block entity that cannot save itself keeps what it is
        }
        return own.getString("id").equals(nbt.getString("id"));
    }

    /**
     * Whether the host's data for a block entity builds it anew ({@link #REBUILD}): a mod's, but the one the
     * guest's open menu or screen works on ({@link ShownEntity}), so it keeps the block entity it shows.
     */
    static boolean rebuilds(PlayerEntity player, BlockEntity existing) {
        if (System.getProperty(REBUILD) == null || player == null || !ShownEntity.ofMod(existing.getClass())) {
            return false;
        }
        Object menu = player.menu == player.playerMenu ? null : player.menu;
        return !ShownEntity.by(menu, GuestSync.minecraft == null ? null : GuestSync.minecraft.screen, existing);
    }
}
