import net.minecraft.client.gui.screen.inventory.menu.InventoryMenuScreen;
import net.minecraft.entity.mob.player.PlayerInventory;

/** The box's screen. It draws nothing: the acceptance runs without a window. */
public class LzBoxScreen extends InventoryMenuScreen {
    public LzBoxScreen(PlayerInventory inventory, LzBox box) {
        super(new LzBoxMenu(inventory, box));
    }

    @Override
    public void renderMenuBackground(float tickDelta) {
    }
}
