package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;

/** Told of each ore dictionary registration, the earlier ones included. */
public interface IOreHandler {
    void registerOre(String name, ItemStack ore);
}
