import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;

/** The charger's block entity: one charge a world tick, up to 100. */
public class LzCharger extends BlockEntity {
    public static final int FULL = 100;
    public int charge;

    @Override
    public void tick() {
        if (charge < FULL) {
            charge++;
        }
    }

    @Override
    public void readNbt(NbtCompound tag) {
        super.readNbt(tag);
        charge = tag.getInt("LzCharge");
    }

    @Override
    public void writeNbt(NbtCompound tag) {
        super.writeNbt(tag);
        tag.putInt("LzCharge", charge);
    }
}
