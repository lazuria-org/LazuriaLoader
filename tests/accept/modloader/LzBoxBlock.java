import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.world.World;

/** The box: using it opens its screen through ModLoader, as a single-player mod does. */
public class LzBoxBlock extends BlockWithBlockEntity {
    public LzBoxBlock(int id) {
        super(id, 9, Material.WOOD);
    }

    @Override
    public BlockEntity createBlockEntity() {
        return new LzBox();
    }

    @Override
    public boolean use(World world, int x, int y, int z, PlayerEntity player) {
        BlockEntity found = world.getBlockEntity(x, y, z);
        if (found instanceof LzBox) {
            ModLoader.OpenGUI(player, new LzBoxScreen(player.inventory, (LzBox) found));
        }
        return true;
    }
}
