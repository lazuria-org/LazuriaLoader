package lazuria.multiplayer.game.world;

import lazuria.api.AdapterContext;
import lazuria.multiplayer.WorldHooks;
import lazuria.multiplayer.game.modcode.ModTicks;
import lazuria.multiplayer.modcode.ModQuietSets;
import net.minecraft.world.World;

/** What mods do in a host's world, handed to its rules. */
public final class WorldBridge implements WorldHooks {
    public boolean refuse(Object chunk, int x, int y, int z, int id, int meta) {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        return host != null && host.edits.veto((net.minecraft.world.chunk.WorldChunk) chunk, x, y, z, id, meta);
    }

    public boolean refuseTile(Object world, int x, int y, int z, boolean reading) {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        return host != null && host.plugins.active() && host.edits.refuseTile((World) world, x, y, z, reading);
    }

    public boolean vetoPiston(Object world, int x, int y, int z, int event, int face) {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        return host != null && host.plugins.active()
                && host.edits.piston((World) world, x, y, z, event, face);
    }

    public void machineOwner(Object tile, Object nbt, boolean saving) {
        lazuria.multiplayer.game.plugins.MachineOwners.transfer(tile, (net.minecraft.nbt.NbtCompound) nbt, saving);
    }

    public void installed(Object chunk, int dx, int y, int dz, Object tile) {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        if (host != null && host.plugins.active()) {
            host.edits.installed((net.minecraft.world.chunk.WorldChunk) chunk, dx, y, dz, tile);
        }
    }

    public boolean harvest(Object machine, int x, int y, int z) {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        return host == null || !host.plugins.active() || host.edits.harvest(machine, x, y, z);
    }

    public void endHarvest() {
        lazuria.multiplayer.game.server.Host host = lazuria.multiplayer.game.server.Host.running;
        if (host != null) host.edits.endAction();
    }

    public WorldBridge(AdapterContext context) {
        lazuria.multiplayer.game.modcode.SideSplit.start(context);
    }

    @Override
    public boolean blockEntityRuns(Object blockEntity) {
        return ModTicks.blockEntity(blockEntity);
    }

    @Override
    public boolean entityRuns(Object entity, boolean rides) {
        return ModTicks.entity(entity, rides);
    }

    @Override
    public void tickingChunks(Object world) {
        KeptChunks.active((World) world);
    }

    @Override
    public ModQuietSets.Setter quietSetter() {
        return new QuietBlocks();
    }
}
