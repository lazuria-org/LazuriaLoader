import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/** The box's block entity: one stack, and the count the tick hook advances. */
public class LzBox extends BlockEntity implements Inventory {
    public ItemStack item;
    public int ticks;

    @Override
    public void readNbt(NbtCompound tag) {
        super.readNbt(tag);
        ticks = tag.getInt("LzTicks");
        item = tag.contains("LzItem") ? new ItemStack(tag.getCompound("LzItem")) : null;
    }

    @Override
    public void writeNbt(NbtCompound tag) {
        super.writeNbt(tag);
        tag.putInt("LzTicks", ticks);
        if (item != null) {
            tag.putCompound("LzItem", item.writeNbt(new NbtCompound()));
        }
    }

    @Override
    public int getSize() {
        return 1;
    }

    @Override
    public ItemStack getItem(int slot) {
        return item;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (item == null) {
            return null;
        }
        ItemStack taken;
        if (item.size <= amount) {
            taken = item;
            item = null;
        } else {
            taken = item.split(amount);
        }
        changed();
        return taken;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        item = stack;
        changed();
    }

    /** Saves the change and logs what the box holds now, and in which world. */
    private void changed() {
        markDirty();
        System.out.println("LZFIX box item " + (item == null ? "empty" : item.id + "x" + item.size) + " multiplayer "
                + (world != null && world.isMultiplayer));
    }

    @Override
    public String getInventoryName() {
        return "Lz Box";
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public boolean isValid(PlayerEntity player) {
        return world.getBlockEntity(x, y, z) == this && player.squaredDistanceTo(x + 0.5, y + 0.5, z + 0.5) <= 64.0;
    }
}
