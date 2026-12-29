package lazuria.mods.patches.railcraft;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.InventoryPatch;

public final class StoragePatch extends InventoryPatch {
    private static final String SHA = "994bda2ca960fd931482b47858a74a46ebd3fef7684c1213ed1a52846c8f56b6";

    @Override
    public String id() {
        return "mod-patch.railcraft-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        transfers(context, SHA, "railcraft/common/api/InventoryTools",
                "isRoomForStack", "moveItemStack");
    }
}
