package lazuli.loader.adapter.bridge125.api.forge;

import net.minecraft.inventory.Inventory;

/** An inventory whose slots differ by side; read by mods (pipes), not by the game. */
public interface ISidedInventory extends Inventory {
    int getStartInventorySide(int side);

    int getSizeInventorySide(int side);
}
