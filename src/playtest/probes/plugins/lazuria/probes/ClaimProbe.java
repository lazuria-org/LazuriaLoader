package lazuria.probes;

import lazuria.multiplayer.game.guest.Guest;
import lazuria.multiplayer.game.plugins.WorldEdits;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.world.HostExplosions;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import net.minecraft.world.explosion.Explosion;

/** Disposable stock world only. The probe intentionally uses the game half to act as an independent writer. */
public final class ClaimProbe implements ServerPlugin {
    private Context context;

    public void enable(Context context) {
        this.context = context;
        context.command("claimprobe", "", (sender, args) -> {
            if (sender.console()) return;
            run(Host.running.playing().get(0));
            sender.reply("Claim checks OK");
        });
    }

    private void claim(int x, int z, String owner) {
        Host.running.plugins.dispatch("plugin:claims", "claim 0 " + x + " " + z + " " + owner,
                "CONSOLE", true, true, context::log);
    }

    private void expect(boolean ok, String name) {
        if (!ok) throw new IllegalStateException(name);
        context.log("PASS " + name);
    }

    @SuppressWarnings("unchecked")
    private void run(Guest guest) {
        Host host = guest.host;
        World world = host.world;
        Vec3i spawn = world.getSpawnPoint();
        int x = (spawn.x >> 4) << 4, y = 110, z = spawn.z;
        claim(x, z, "-");
        claim(x - 1, z, "-");
        for (int i = -3; i < 3; i++) {
            world.setBlock(x + i, y, z, 0);
            world.setBlock(x + i, y + 1, z, 0);
        }
        world.setBlock(x, y, z, 1);
        world.setBlock(x - 2, y, z, 33);
        world.setBlock(x - 1, y, z, 1);
        world.setBlock(x - 1, y + 1, z, 54);
        world.setBlock(x, y + 1, z, 54);
        world.setBlock(x + 7, y, z, 1);
        expect(!context.setBlock(0, x + 7, y, z, 0, 0) && world.getBlock(x + 7, y, z) == 1,
                "Bukkit cancelled an unclaimed break");
        world.setBlock(x + 7, y, z, 0);
        claim(x, z, "Other");
        expect(WorldEdits.blocked(guest, x, y, z), "outsider use denied");
        expect(WorldEdits.containerBlocked(guest, x - 1, y + 1, z), "double chest across border denied");
        BlockEntity local = world.getBlockEntity(x - 1, y + 1, z);
        expect(local != null && world.getBlockEntity(x, y + 1, z) != null, "both inventories present");
        BlockEntity locked = world.getBlockEntity(x, y + 1, z);
        NbtCompound original = new NbtCompound();
        locked.writeNbt(original);
        BlockEntity replacement = BlockEntity.fromNbt(original);
        host.edits.machine(local, () -> {
            expect(world.getBlockEntity(x - 1, y + 1, z) == local, "machine can read itself");
            expect(world.getBlockEntity(x, y + 1, z) == null, "foreign machine inventory lookup denied");
        });
        host.edits.machine(local, () -> world.removeBlockEntity(x, y + 1, z));
        expect(world.getBlockEntity(x, y + 1, z) == locked, "foreign machine inventory removal denied");
        host.edits.machine(local, () -> world.setBlockEntity(x, y + 1, z, replacement));
        expect(world.getBlockEntity(x, y + 1, z) == locked, "foreign machine inventory replacement denied");
        host.as(guest.player, () -> expect(world.getBlockEntity(x, y + 1, z) == null,
                "foreign player inventory lookup denied"));
        host.as(guest.player, () -> expect(!world.setBlock(x, y, z, 0), "outsider write denied"));
        expect(!context.setBlock(0, x, y, z, 0, 0), "plugin write denied");
        world.setBlockMetadataQuietly(x, y, z, 5);
        expect(world.getBlockMetadata(x, y, z) == 0, "metadata denied");
        world.addBlockEvent(x - 2, y, z, 0, 5);
        expect(world.getBlock(x - 1, y, z) == 1 && world.getBlock(x, y, z) == 1
                && world.getBlock(x + 1, y, z) == 0, "piston boundary");
        Explosion explosion = new Explosion(world, null, x, y, z, 1.0F);
        explosion.damagedBlocks.add(new BlockPos(x, y, z));
        explosion.damagedBlocks.add(new BlockPos(x - 1, y, z));
        HostExplosions.blocks(host, world, explosion);
        expect(world.getBlock(x, y, z) == 1 && world.getBlock(x - 1, y, z) == 0, "explosion filtered");
        claim(x, z, guest.name);
        expect(!WorldEdits.blocked(guest, x, y, z), "owner use allowed");
        host.as(guest.player, () -> expect(world.setBlock(x, y, z, 54), "owner place allowed"));
        BlockEntity tile = world.getBlockEntity(x, y, z);
        NbtCompound tag = new NbtCompound();
        tile.writeNbt(tag);
        expect(guest.name.equals(tag.getString("LazuriaMachineOwner")), "tile owner saved");
        BlockEntity restored = BlockEntity.fromNbt(tag);
        NbtCompound copy = new NbtCompound();
        restored.writeNbt(copy);
        expect(guest.name.equals(copy.getString("LazuriaMachineOwner")), "tile owner read");
        claim(x, z, "-");
    }
}
