package lazuria.mods.bridge125.api.era.moves;

import lazuria.mods.bridge125.api.era.Players;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

/**
 * A 1.2.5 mod's bow, which its own code shoots as it is let go, or once it was drawn long enough (Thaumcraft's bone bow).
 * Built on Beta's, it shot Beta's arrow at each click: no bone arrow, no wear. A click begins to draw it, with an arrow
 * at hand, as 1.2.5's does; Beta's own bow is as it was.
 */
public final class Bows {
    /** What 1.2.5 gives a bow to be drawn in: an hour. */
    private static final int HOUR = 72000;

    private Bows() {
    }

    /** How long the item may be in use: its own word, or a bow's hour for a mod's bow that has none. */
    public static int hour(Item item) {
        return item instanceof BowItem && Players.letsGo(item) ? HOUR : 0;
    }

    /** A click with a bow: true when it is a mod's, which is drawn from here on. */
    public static boolean drawn(Object bow, ItemStack stack, World world, PlayerEntity player) {
        if (!Players.letsGo((Item) bow)) {
            return false;
        }
        if (Players.contains(player.inventory, Item.ARROW.id)) {
            Players.useItem(player, stack, Players.useDuration((Item) bow, stack));
        }
        return true;
    }
}
