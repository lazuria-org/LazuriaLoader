package lazuria.probes;

import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/** Disposable SilverPack only. Exercise inventory lookup in the context of a real pipe tile.
 * This covers the World hook, not a transport implementation retaining a cached inventory. */
public final class PipeBoundaryProbe implements ServerPlugin {
    public void enable(Context context) {
        context.command("checkpipe", "test.probe", (sender, args) -> {
            if (!sender.console()) return;
            Host host = Host.running;
            World world = host.world;
            Vec3i spawn = world.getSpawnPoint();
            int x = (spawn.x >> 4) << 4, z = spawn.z, y = 103;
            int id = -1;
            for (Block block : Block.BY_ID) {
                if (block != null && block.getClass().getSimpleName().equals("BlockGenericPipe")) id = block.id;
            }
            if (id < 0) throw new IllegalStateException("Missing pipe");
            claim(context, x, z, "-");
            claim(context, x - 1, z, "-");
            world.setBlock(x, y, z, 54);
            world.setBlock(x - 1, y, z, id);
            Inventory chest = (Inventory) world.getBlockEntity(x, y, z);
            BlockEntity pipe = world.getBlockEntity(x - 1, y, z);
            if (pipe == null || chest == null) throw new IllegalStateException("Missing fixture");
            chest.setItem(0, new ItemStack(1, 1, 0));
            claim(context, x, z, "Alex");
            try {
                host.edits.machine(pipe, () -> {
                    if (world.getBlockEntity(x, y, z) != null) throw new AssertionError("inventory exposed");
                });
                if (chest.getItem(0).size != 1) throw new AssertionError("inventory changed");
            } finally {
                claim(context, x, z, "-");
            }
            host.edits.machine(pipe, () -> {
                if (world.getBlockEntity(x, y, z) != chest) throw new AssertionError("control failed");
            });
            chest.setItem(0, null);
            world.setBlock(x - 1, y, z, 0);
            world.setBlock(x, y, z, 0);
            context.log("PASS pipe lookup blocked across claim and allowed after release");
        });
    }

    private void claim(Context context, int x, int z, String owner) {
        Host.running.plugins.dispatch("plugin:claims", "claim 0 " + x + " " + z + " " + owner,
                "CONSOLE", true, true, context::log);
    }
}
