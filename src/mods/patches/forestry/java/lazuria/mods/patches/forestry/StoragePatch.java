package lazuria.mods.patches.forestry;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.InventoryPatch;

public final class StoragePatch extends InventoryPatch {
    private static final String SHA = "945d9bf8fae160b7d6fa67c360de6281b45d951ed8fc4e68c7db14bb42ddb712";

    @Override
    public String id() {
        return "mod-patch.forestry-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        transfers(context, SHA, "forestry/core/utils/StackUtils",
                "stowInInventory", "mergeStacks", "condenseStacks");
        transfers(context, SHA, "forestry/core/utils/GenericInventoryAdapter",
                "tryAddStack");
        transfers(context, SHA, "forestry/storage/ItemBackpack",
                "tryChestTransfer", "tryChestReceive", "tryStowing");
        transfers(context, SHA, "forestry/storage/ResupplyHandler",
                "topOffPlayerInventory");
        transfers(context, SHA, "forestry/storage/PickupHandlerStorage",
                "topOffPlayerInventory");
    }
}
