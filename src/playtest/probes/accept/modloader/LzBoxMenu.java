import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.entity.mob.player.PlayerInventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;

/** The box's menu: its slot first, then the player's 27 inventory slots and 9 hotbar slots. */
public class LzBoxMenu extends InventoryMenu {
    private final LzBox box;

    public LzBoxMenu(PlayerInventory inventory, LzBox box) {
        this.box = box;
        addSlot(new InventorySlot(box, 0, 80, 35));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new InventorySlot(inventory, column + row * 9 + 9, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new InventorySlot(inventory, column, 8 + column * 18, 142));
        }
    }

    @Override
    public boolean isValid(PlayerEntity player) {
        return box.isValid(player);
    }
}
