package lazuria.mods.patches.redpower;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.InventoryPatch;

public final class StoragePatch extends InventoryPatch {
    private static final String SHA = "e9873e96bd970ebe7e3e430a1d0bcc21d06fd7d4e1c8906b41d83c7d367bb07d";

    @Override
    public String id() {
        return "mod-patch.redpower-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        transfers(context, SHA, "eloraam/core/MachineLib",
                "addToInventoryCore");
    }
}
