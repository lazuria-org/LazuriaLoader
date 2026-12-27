import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/** The wrench: Forge asks it first on a block use, and on a charger it empties the charge. */
public class LzWrench extends Item implements forge.IUseItemFirst {
    public LzWrench(int id) {
        super(id);
        setMaxStackSize(1);
    }

    @Override
    public boolean onItemUseFirst(ItemStack stack, PlayerEntity player, World world, int x, int y, int z, int face) {
        BlockEntity found = world.getBlockEntity(x, y, z);
        if (!(found instanceof LzCharger)) {
            return false;
        }
        ((LzCharger) found).charge = 0;
        System.out.println("LZFIX wrench reset " + x + " " + y + " " + z + " multiplayer " + world.isMultiplayer);
        return true;
    }
}
