import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * The Forge 1.0.7 fixture of the mixed-host acceptance, shipped as a jar-mod: a charger block (id 202)
 * that draws from Forge's texture provider and whose block entity charges to 100, and a wrench item (1256) that
 * resets a charger through Forge's use-first hook.
 */
public class mod_LzForge extends BaseMod {
    public static final int CHARGER_ID = 202;
    public static final int WRENCH_ID = 1000;
    public static final Block CHARGER = new LzChargerBlock(CHARGER_ID).setStrength(1.0F).setKey("lzCharger");
    public static final Item WRENCH = new LzWrench(WRENCH_ID).setSprite(5).setKey("lzWrench");

    public mod_LzForge() {
        ModLoader.RegisterBlock(CHARGER);
        ModLoader.RegisterTileEntity(LzCharger.class, "LzCharger");
        ModLoader.AddName(CHARGER, "Lz Charger");
        ModLoader.AddName(WRENCH, "Lz Wrench");
    }

    @Override
    public String Version() {
        return "1.0";
    }
}
