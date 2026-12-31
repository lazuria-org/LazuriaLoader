package lazuria.probes;

import java.lang.reflect.Method;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/** Disposable Silver world only. Drive the installed factory's arrival callback at a chunk boundary. */
public final class QuarryProbe implements ServerPlugin {
    private Context context;

    public void enable(Context context) {
        this.context = context;
        context.command("quarryprobe", "test.probe", (sender, args) -> {
            if (!sender.console()) return;
            try {
                run();
            } catch (Throwable failure) {
                failure.printStackTrace();
                throw new IllegalStateException("quarry probe failed", failure);
            }
        });
    }

    private void claim(int x, int z, String owner) {
        Host.running.plugins.dispatch("plugin:claims", "claim 0 " + x + " " + z + " " + owner,
                "CONSOLE", true, true, context::log);
    }

    private void run() throws Exception {
        Host host = Host.running;
        World world = host.world;
        Vec3i spawn = world.getSpawnPoint();
        int x = (spawn.x >> 4) << 4, y = 110, z = spawn.z;
        int id = 0;
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().endsWith(".BlockQuarry")) id = block.id;
        }
        if (id == 0) throw new IllegalStateException("No quarry");
        if (Boolean.getBoolean("quarry.resume")) {
            if (world.getBlock(x, y - 1, z) != 1 || world.setBlockQuietly(x, y - 1, z, 0)
                    || world.getBlock(x, y - 1, z) != 1) throw new IllegalStateException("unprotected after restart");
            Inventory saved = (Inventory) world.getBlockEntity(x - 1, y + 1, z);
            if (count(saved) != 0) throw new IllegalStateException("duplicate after restart");
            context.log("PASS saved claim, block and empty chest");
            return;
        }
        claim(x, z, "-");
        claim(x - 1, z, "-");
        world.setBlock(x - 1, y, z, 0);
        world.setBlock(x - 1, y + 1, z, 0);
        world.setBlock(x - 1, y, z, id);
        world.setBlock(x - 1, y + 1, z, 54);
        world.setBlock(x - 3, y, z, 0);
        world.setBlock(x - 3, y + 1, z, 0);
        world.setBlock(x - 3, y, z, id);
        world.setBlock(x - 3, y + 1, z, 54);
        world.setBlock(x, y - 1, z, 1);
        BlockEntity tile = world.getBlockEntity(x - 1, y, z);
        Inventory chest = (Inventory) world.getBlockEntity(x - 1, y + 1, z);
        BlockEntity other = world.getBlockEntity(x - 3, y, z);
        Inventory otherChest = (Inventory) world.getBlockEntity(x - 3, y + 1, z);
        Class<?> type = tile.getClass();
        type.getField("targetX").setInt(other, x);
        type.getField("targetY").setInt(other, y);
        type.getField("targetZ").setInt(other, z);
        type.getField("targetX").setInt(tile, x);
        type.getField("targetY").setInt(tile, y);
        type.getField("targetZ").setInt(tile, z);
        Method reached = null;
        for (Method method : type.getMethods()) if (method.getName().equals("positionReached")) reached = method;
        if (reached == null || count(chest) != 0) throw new IllegalStateException("Invalid fixture");
        claim(x, z, "Alex");
        boolean direct = world.setBlockQuietly(x, y - 1, z, 0);
        if (direct || world.getBlock(x, y - 1, z) != 1) throw new IllegalStateException("quiet write escaped");
        int baseline = world.entities.size();
        for (int n = 0; n < 3; n++) reached.invoke(tile, new Object[] {null});
        reached.invoke(other, new Object[] {null});
        if (count(otherChest) != 0) throw new IllegalStateException("second quarry delivered");
        int retained = world.getBlock(x, y - 1, z);
        context.log("DENIED type=" + type.getName() + " block=" + retained + " chest=" + count(chest)
                + " extraEntities=" + (world.entities.size() - baseline));
        if (retained != 1 || count(chest) != 0 || world.entities.size() != baseline) {
            throw new IllegalStateException("denied dig had side effects");
        }
        claim(x, z, "-");
        reached.invoke(tile, new Object[] {null});
        reached.invoke(other, new Object[] {null});
        if (count(otherChest) != 0) throw new IllegalStateException("second quarry duplicated");
        context.log("ALLOWED block=" + world.getBlock(x, y - 1, z) + " chest=" + count(chest));
        if (world.getBlock(x, y - 1, z) != 0 || count(chest) != 1) throw new IllegalStateException("control failed");
        context.log("PASS two quarries one target");
        world.setBlock(x, y - 1, z, 1);
        for (int slot = 0; slot < chest.getSize(); slot++) chest.setItem(slot, null);
        claim(x, z, "Alex");
        context.log("PASS quarry boundary");
    }

    private static int count(Inventory inventory) {
        int total = 0;
        for (int i = 0; i < inventory.getSize(); i++) {
            ItemStack item = inventory.getItem(i);
            if (item != null) total += item.size;
        }
        return total;
    }
}
