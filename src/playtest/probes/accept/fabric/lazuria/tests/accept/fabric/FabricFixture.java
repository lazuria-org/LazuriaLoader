package lazuria.tests.accept.fabric;

import net.fabricmc.api.ModInitializer;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.item.BlockItem;

/**
 * The Fabric fixture of the mixed-host acceptance: a plain block (id 200) a hand breaks and drops as
 * itself, and its item. Written in Feather names and remapped to intermediary, as a Fabric mod ships.
 */
public final class FabricFixture implements ModInitializer {
    public static final int BLOCK_ID = 200;

    @Override
    public void onInitialize() {
        Block block = new Block(BLOCK_ID, 4, Material.WOOD).setStrength(0.5F).setKey("lzFabricBlock");
        new BlockItem(block.id - 256);
        System.out.println("LZFIX fabric block " + block.id);
    }
}
