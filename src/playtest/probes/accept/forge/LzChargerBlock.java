import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;

/** The charger block: its sprite comes from the file Forge's texture provider names. */
public class LzChargerBlock extends BlockWithBlockEntity implements forge.ITextureProvider {
    public LzChargerBlock(int id) {
        super(id, 22, Material.WOOD);
    }

    @Override
    public BlockEntity createBlockEntity() {
        return new LzCharger();
    }

    @Override
    public String getTextureFile() {
        return "/terrain.png";
    }
}
