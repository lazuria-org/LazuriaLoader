package lazuria.multiplayer.game.plugins;

import java.util.LinkedHashMap;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.plugins.api.ServerPlugin.Cause;
import lazuria.multiplayer.plugins.api.ServerPlugin.Change;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.explosion.Explosion;

/** Preflight side-effectful actions and consume an approval once at the corresponding chunk write. */
public final class WorldEdits {
    private final Host host;
    private final Map<WorldChunk, Map<Integer, Change>> pending = new LinkedHashMap<>();
    private Map<BlockPos, Change> explosion;
    private BlockEntity machine;
    private Change approved;
    String plugin;

    public WorldEdits(Host host) { this.host = host; }

    public static boolean blocked(lazuria.multiplayer.game.guest.Guest guest, int x, int y, int z) {
        Host host = guest.host;
        if (host == null || host.plugins == null || !host.plugins.active()) return false;
        World world = guest.player.world;
        if (y < 0 || y >= 128 || !world.isChunkLoaded(x, y, z)) return true;
        int id = world.getBlock(x, y, z);
        return !host.plugins.allow(new Change(Cause.INTERACTION, guest.name, world.dimension.id, x, y, z,
                id, id, world.getBlockMetadata(x, y, z)));
    }

    /** Preflight the moving line as a unit. A per-cell veto halfway through a move can duplicate its contents. */
    public boolean piston(World world, int x, int y, int z, int event, int face) {
        if (host.realms.of(world) == null || face < 0 || face > 5) return false;
        int base = world.getBlock(x, y, z);
        if (base != 29 && base != 33) return false;
        int dx = face == 5 ? 1 : face == 4 ? -1 : 0;
        int dy = face == 1 ? 1 : face == 0 ? -1 : 0;
        int dz = face == 3 ? 1 : face == 2 ? -1 : 0;
        int last = event == 0 ? 13 : base == 29 ? 2 : 1;
        for (int step = 0; step <= last; step++) {
            int bx = x + dx * step, by = y + dy * step, bz = z + dz * step;
            if (by < 0 || by >= 128 || !world.isChunkLoaded(bx, by, bz)) return true;
            int id = world.getBlock(bx, by, bz);
            if (!host.plugins.allow(new Change(Cause.PISTON, "", world.dimension.id, bx, by, bz, id, id, 0))) return true;
            if (event == 0 && id == 0) break;
        }
        return false;
    }

    public static boolean containerBlocked(lazuria.multiplayer.game.guest.Guest guest, int x, int y, int z) {
        if (blocked(guest, x, y, z)) return true;
        if (guest.host == null || guest.host.plugins == null || !guest.host.plugins.active()) return false;
        World world = guest.player.world;
        if (world.getBlock(x, y, z) != 54) return false;
        // Either half of a double chest exposes both inventories.
        for (int direction = 0; direction < 4; direction++) {
            int bx = x + (direction == 0 ? 1 : direction == 1 ? -1 : 0);
            int bz = z + (direction == 2 ? 1 : direction == 3 ? -1 : 0);
            if (world.getBlock(bx, y, bz) == 54 && blocked(guest, bx, y, bz)) return true;
        }
        return false;
    }

    /** Cover World lookups and replacements during a guest action or machine tick. Leave chunk loading alone. */
    public boolean refuseTile(World world, int x, int y, int z, boolean reading) {
        BlockEntity source = machine;
        if (source == null) {
            if (host.borrowed || host.context == null || host.context.guest == null
                    || host.context.world != world || host.realms.of(world) == null) return false;
            return !host.plugins.allow(new Change(Cause.INTERACTION, host.context.guest.name, world.dimension.id,
                    x, y, z, -1, -1, 0));
        }
        if (host.realms.of(world) == null || reading && source.world == world
                && x == source.x && y == source.y && z == source.z) return false;
        return !host.plugins.allow(new Change(Cause.MACHINE, origin(source), MachineOwners.owner(source),
                world.dimension.id, x, y, z, -1, -1, 0));
    }

    public void installed(WorldChunk chunk, int dx, int y, int dz, Object tile) {
        Map<Integer, Change> cells = pending.get(chunk);
        Change entry = cells == null ? null : cells.get(dx << 11 | dz << 7 | y);
        if (entry != null && entry.cause == Cause.PLAYER && entry.before != entry.after && entry.after != 0
                && host.context != null && !host.borrowed && host.context.guest != null
                && host.context.guest.name.equals(entry.actor) && chunk.getBlockAt(dx, y, dz) == entry.after) {
            MachineOwners.placed(tile, entry.actor);
        }
    }

    public void machine(BlockEntity entity, Runnable tick) {
        BlockEntity previous = machine;
        Change prior = approved;
        machine = entity;
        approved = null;
        try {
            tick.run();
        } finally {
            machine = previous;
            approved = prior;
        }
    }

    public void explosion(World world, Explosion blast, Runnable damage) {
        Map<BlockPos, Change> previous = explosion;
        explosion = new LinkedHashMap<>();
        try {
            java.util.Iterator<?> entries = blast.damagedBlocks.iterator();
            while (entries.hasNext()) {
                BlockPos at = (BlockPos) entries.next();
                int id = world.getBlock(at.x, at.y, at.z);
                if (id == 0) continue;
                Change change = new Change(Cause.EXPLOSION, "", world.dimension.id, at.x, at.y, at.z, id, 0, 0);
                if (host.plugins.allow(change)) explosion.put(at, change);
                else entries.remove();
            }
            damage.run();
        } finally {
            explosion = previous;
        }
    }

    private static String origin(BlockEntity entity) {
        return entity.getClass().getName() + "@" + entity.x + "," + entity.y + "," + entity.z;
    }

    public boolean harvest(Object tile, int x, int y, int z) {
        BlockEntity entity = (BlockEntity) tile;
        World world = entity.world;
        int before = world.getBlock(x, y, z);
        if (before == 0 || approved != null) return false;
        return preflight(new Change(Cause.MACHINE, origin(entity), MachineOwners.owner(entity), world.dimension.id,
                x, y, z, before, 0, 0));
    }

    public boolean dig(String name, World world, int x, int y, int z, int before) {
        return preflight(new Change(Cause.PLAYER, name, world.dimension.id, x, y, z, before, 0, 0));
    }

    private boolean preflight(Change change) {
        approved = null;
        if (!host.plugins.allow(change)) return false;
        approved = change;
        return true;
    }

    public void endAction() { approved = null; }

    public boolean veto(WorldChunk chunk, int dx, int y, int dz, int id, int meta) {
        if (!host.plugins.active() || y < 0 || y >= 128 || host.realms.of(chunk.world) == null) return false;
        if (Thread.currentThread() != host.gameThread) return true;
        int x = (chunk.chunkX << 4) + dx, z = (chunk.chunkZ << 4) + dz;
        int before = chunk.getBlockAt(dx, y, dz);
        int dim = chunk.world.dimension.id;
        if (id == -1) id = before;
        if (before == id && chunk.getBlockMetadataAt(dx, y, dz) == meta) return false;
        Change change = null;
        if (plugin == null && id == 0 && explosion != null) {
            change = explosion.remove(new BlockPos(x, y, z));
        } else if (plugin == null && id == 0 && approved != null && approved.before == before
                && approved.x == x && approved.y == y && approved.z == z && approved.dimension == dim) {
            change = approved;
            approved = null;
        }
        if (change == null) {
            boolean player = !host.borrowed && host.context != null && host.context.guest != null;
            Cause cause = plugin != null ? Cause.PLUGIN : explosion != null ? Cause.EXPLOSION
                    : machine != null ? Cause.MACHINE : player ? Cause.PLAYER : Cause.WORLD;
            String actor = cause == Cause.PLUGIN ? plugin : cause == Cause.MACHINE ? origin(machine)
                    : cause == Cause.PLAYER ? host.context.guest.name : "";
            String owner = cause == Cause.MACHINE ? MachineOwners.owner(machine) : cause == Cause.PLAYER ? actor : "";
            change = new Change(cause, actor, owner, dim, x, y, z, before, id, meta);
            if (!host.plugins.allow(change)) return true;
        }
        if (host.plugins.observing() || change.cause == Cause.PLAYER && before != id && id != 0) {
            pending.computeIfAbsent(chunk, key -> new LinkedHashMap<>()).put(dx << 11 | dz << 7 | y, change);
        } else if (pending.containsKey(chunk)) {
            pending.get(chunk).remove(dx << 11 | dz << 7 | y);
        }
        return false;
    }

    /** Coalesce edits per cell. Inspect the existing chunk without causing another chunk load. */
    public void flush() {
        approved = null;
        if (pending.isEmpty()) return;
        if (!host.plugins.observing()) {
            pending.clear();
            return;
        }
        Map<WorldChunk, Map<Integer, Change>> snapshot = new LinkedHashMap<>(pending);
        pending.clear();
        snapshot.forEach((chunk, edits) -> edits.values().forEach(change -> {
            int dx = change.x & 15, dz = change.z & 15;
            if (chunk.getBlockAt(dx, change.y, dz) == change.after
                    && chunk.getBlockMetadataAt(dx, change.y, dz) == change.metadata) host.plugins.changed(change);
        }));
    }
}
