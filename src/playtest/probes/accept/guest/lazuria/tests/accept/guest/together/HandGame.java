package lazuria.tests.accept.guest.together;

import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * A hosted case whose guest puts each stack into a block by hand ({@code guests125 --hand}): it opens the block with an
 * empty hand, takes the stack from its own inventory, clicks the block's slot and closes the screen, all in the tick
 * the case puts it, so the original's trace still says what must follow. A block with no screen, or whose screen shows
 * no such slot or refuses the stack, gets it as the case gives it, and the log says so ({@code HAND}).
 */
final class HandGame extends HostedGame {
    /** The guest's own slot the stack waits in: the first one above its hotbar. */
    private static final int OWN = 9;
    private final Host host;
    private final Mate mate;

    HandGame(Host host, Mate mate) {
        super(host, mate);
        this.host = host;
        this.mate = mate;
    }

    @Override
    public boolean put(int x, int y, int z, int slot, int[] stack) {
        String why = stack == null || mate.player().menu != mate.player().playerMenu ? "a screen is open"
                : byHand(x, y, z, slot, stack);
        System.out.println("HAND " + x + " " + y + " " + z + " slot " + slot + " " + text(stack) + ": "
                + (why == null ? "put" : why));
        return why == null || base.put(x, y, z, slot, stack);
    }

    /** Null once the block holds the stack, else why the guest could not put it there. */
    private String byHand(int x, int y, int z, int slot, int[] stack) {
        BlockEntity entity = host.world.getBlockEntity(x, y, z);
        if (!(entity instanceof Inventory)) {
            return "holds nothing";
        }
        int[] held = triple(mate.player().inventory.getSelectedItem());
        int[] own = triple(mate.player().inventory.items[OWN]);
        hold(null);
        use(x, y, z, 1);
        mate.act("declare"); // the clicks of a player come ticks after its screen opened
        try {
            InventoryMenu menu = mate.player().menu;
            if (menu == mate.player().playerMenu) {
                return "opens no screen";
            }
            int to = showing(menu, (Inventory) entity, slot);
            int from = showing(menu, mate.player().inventory, OWN);
            if (to < 0 || from < 0) {
                return "its screen shows no such slot";
            }
            give(OWN, stack);
            click(from, 0, false);
            click(to, 0, false);
            if (mate.player().inventory.getCursorItem() != null) {
                click(from, 0, false);
                return "its screen takes no such stack";
            }
            ItemStack in = ((Inventory) entity).getItem(slot);
            return in != null && in.id == stack[0] && in.size == stack[2] ? null : "the slot holds " + text(triple(in));
        } finally {
            closeScreen();
            give(OWN, own);
            hold(held);
        }
    }

    /** The menu's slot that shows the inventory's, by the stack it shows as that one is marked; -1 when none does. */
    private static int showing(InventoryMenu menu, Inventory inventory, int index) {
        ItemStack kept = inventory.getItem(index);
        ItemStack mark = new ItemStack(1, 1, 0);
        inventory.setItem(index, mark);
        try {
            for (int i = 0; i < menu.slots.size(); i++) {
                if (((InventorySlot) menu.slots.get(i)).getItem() == mark) {
                    return i;
                }
            }
            return -1;
        } finally {
            inventory.setItem(index, kept);
        }
    }
}
