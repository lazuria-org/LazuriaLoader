package lazuria.tests.accept.guest.together.evening;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;

/** What a stack carries beside its number, damage and count, by its name. */
final class Tagged {
    private Tagged() {
    }

    /** A number of its tag, 0 without one. */
    static int number(ItemStack stack, String name) {
        NbtCompound data = new NbtCompound();
        stack.writeNbt(data);
        return data.contains("tag") ? data.getCompound("tag").getInt(name) : 0;
    }
}
