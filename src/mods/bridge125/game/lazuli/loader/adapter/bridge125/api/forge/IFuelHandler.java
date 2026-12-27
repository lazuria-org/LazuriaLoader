package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.item.ItemStack;

/**
 * Forge 1.2.5's fuel handler: asked, in registration order, how long the furnace burns a stack it does
 * not burn itself, before the mods' {@code addFuel}; the first answer above 0 counts.
 */
public interface IFuelHandler {
    int getItemBurnTime(ItemStack stack);
}
