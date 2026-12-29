package lazuria.mods.patches.ee2;

import lazuria.api.AdapterContext;
import lazuria.mods.patches.InventoryPatch;

public final class StoragePatch extends InventoryPatch {
    private static final String SHA = "29e39dac91c7753bfc67a49741a96b827f2e38edbcf84de49195c57630c70695";

    @Override
    public String id() {
        return "mod-patch.ee2-storage";
    }

    @Override
    public void configure(AdapterContext context) {
        install(context, SHA, "ee/EEMergeLib",
                (node, names) -> remember(node, names, "points", "charged", "addMergeOnCraft"));
        transfers(context, SHA, "ee/TileAlchChest",
                "addItem", "roomFor", "PushStack");
        transfers(context, SHA, "ee/AlchemyBagData",
                "roomFor", "PushStack");
        transfers(context, SHA, "ee/TileCondenser",
                "putInChest", "roomFor", "addItem", "PushStack");
    }
}
