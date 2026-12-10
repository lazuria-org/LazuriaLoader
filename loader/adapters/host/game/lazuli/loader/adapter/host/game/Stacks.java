package lazuli.loader.adapter.host.game;

import net.minecraft.item.ItemStack;

/** Copies and compares of a player's stacks, for a replay that may put an inventory back. */
final class Stacks {
    private Stacks() {
    }

    static ItemStack[] copy(ItemStack[] stacks) {
        ItemStack[] out = new ItemStack[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            out[i] = stacks[i] == null ? null : stacks[i].copy();
        }
        return out;
    }

    static boolean same(ItemStack[] a, ItemStack[] b) {
        for (int i = 0; i < a.length; i++) {
            if (!ItemStack.matches(a[i], b[i])) {
                return false;
            }
        }
        return true;
    }

    static void restore(ItemStack[] from, ItemStack[] to) {
        for (int i = 0; i < from.length; i++) {
            to[i] = from[i] == null ? null : from[i].copy();
        }
    }
}
