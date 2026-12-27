package lazuli.loader.adapter.bridge125.api.forge;

import java.util.ArrayList;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * Forge 1.2.5's block or entity that shears drop from. Forge makes its own sheep, leaves and tall grass
 * shearable this way; Beta's are not, so a mod's tool that tests for this interface finds the mods'
 * own only.
 */
public interface IShearable {
    boolean isShearable(ItemStack item, World world, int x, int y, int z);

    ArrayList<ItemStack> onSheared(ItemStack item, World world, int x, int y, int z, int fortune);
}
