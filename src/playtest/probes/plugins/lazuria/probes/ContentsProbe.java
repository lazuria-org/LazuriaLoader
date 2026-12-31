package lazuria.probes;

import java.util.HashSet;
import java.util.Set;
import lazuria.multiplayer.game.guest.MachineContents;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.plugins.api.ServerPlugin;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;

/** Test only in a disposable SilverPack world. Check real inventories including their last slot. */
public final class ContentsProbe implements ServerPlugin {
    public void enable(Context context) {
        context.command("contentsprobe", "test.probe", (sender, args) -> {
            if (!sender.console()) return;
            World world = Host.running.world;
            Vec3i spawn = world.getSpawnPoint();
            int x = spawn.x + 8, z = spawn.z + 8;
            Set<String> checked = new HashSet<>();
            for (Block block : Block.BY_ID) {
                if (block == null) continue;
                String name = block.getClass().getSimpleName();
                int count;
                switch (name) {
                    case "BlockAdvancedMachines": count = 3; break;
                    case "BlockDetector": count = 16; break;
                    case "BlockBlueprintLibrary":
                    case "BlockAssemblyTable": count = 1; break;
                    default: continue;
                }
                for (int meta = 0; meta < count; meta++) {
                    world.setBlock(x, 112, z, 0);
                    world.setBlockWithMetadata(x, 112, z, block.id, meta);
                    BlockEntity entity = world.getBlockEntity(x, 112, z);
                    if (!(entity instanceof Inventory)) continue;
                    String type = entity.getClass().getSimpleName();
                    if (name.equals("BlockDetector") && !type.matches("TileDetector(Tank|Sheep)")) continue;
                    if (!checked.add(type)) continue;
                    Inventory inventory = (Inventory) entity;
                    int slot = inventory.getSize() - 1;
                    if (slot < 0 || MachineContents.atRisk(entity)) throw new AssertionError(type);
                    inventory.setItem(slot, new ItemStack(287, 1, 0));
                    if (!MachineContents.atRisk(entity) || inventory.getItem(slot).size != 1) throw new AssertionError(type);
                    inventory.setItem(slot, null);
                    if (MachineContents.atRisk(entity)) throw new AssertionError(type);
                    context.log("PASS empty, filled, emptied " + type + " " + block.id + ":" + meta);
                    if (checked.contains("TileDetectorSheep") && checked.contains("TileDetectorTank")
                            && name.equals("BlockDetector")) break;
                }
            }
            world.setBlock(x, 112, z, 0);
            if (checked.size() != 7) throw new AssertionError(checked.toString());
            context.log("PASS seven SilverPack inventories");
        });
    }
}
