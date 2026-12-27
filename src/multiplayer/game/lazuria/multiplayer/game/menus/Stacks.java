package lazuria.multiplayer.game.menus;

import net.minecraft.item.ItemStack;

/** Copies and compares of a player's stacks, for a replay that may put an inventory back. */
public final class Stacks {
    private Stacks() {
    }

    public static ItemStack[] copy(ItemStack[] stacks) {
        ItemStack[] out = new ItemStack[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            out[i] = stacks[i] == null ? null : stacks[i].copy();
        }
        return out;
    }

    public static boolean same(ItemStack[] a, ItemStack[] b) {
        for (int i = 0; i < a.length; i++) {
            if (!ItemStack.matches(a[i], b[i])) {
                return false;
            }
        }
        return true;
    }

    /**
     * Puts the stacks back; a slot the replay left as it was keeps its own stack, so what its watchers see
     * (equipment, compared by the stack itself as on the official server) does not change.
     */
    public static void restore(ItemStack[] from, ItemStack[] to) {
        for (int i = 0; i < from.length; i++) {
            if (!ItemStack.matches(from[i], to[i])) {
                to[i] = from[i] == null ? null : from[i].copy();
            }
        }
    }
}
