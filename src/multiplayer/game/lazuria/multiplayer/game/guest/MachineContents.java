package lazuria.multiplayer.game.guest;

import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/** Machines identified by the two-guest inventory conservation play. Leave the original inventory
 * in place. Some mods drop one of the stacks themselves, so manufacturing drops would duplicate it. */
public final class MachineContents {
    private MachineContents() { }

    // Recheck at harvest. Another guest or a pipe can fill the last slot during a slow dig.
    static boolean refuses(Guest guest, int x, int y, int z) {
        if (!guest.host.settings.protectMachineContents || !atRisk(guest.player.world.getBlockEntity(x, y, z))) {
            return false;
        }
        guest.send(new net.minecraft.network.packet.ChatMessagePacket("Empty this machine before breaking it."));
        return true;
    }

    public static boolean atRisk(BlockEntity entity) {
        if (!(entity instanceof Inventory)) return false;
        switch (entity.getClass().getSimpleName()) {
            case "TileEntityCombPresserBee":
            case "TileEntityIncubatorBee":
            case "JBTileEntityDynamo":
            case "TileBlueprintLibrary":
            case "TileAssemblyTable":
            case "TileDetectorTank":
            case "TileDetectorSheep":
            case "TileEntityRotaryMacerator":
            case "TileEntitySingularityCompressor":
            case "TileEntityCentrifugeExtractor":
                Inventory inventory = (Inventory) entity;
                for (int i = 0; i < inventory.getSize(); i++) {
                    ItemStack stack = inventory.getItem(i);
                    if (stack != null && stack.size > 0) return true;
                }
                return false;
            default:
                return false;
        }
    }
}
