package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * One guest keeps an IC2 trade-o-mat, the other buys at it: the keeper sets it down beside a chest of diamonds and asks
 * eight gold ingots for one, the buyer gets the buyer's menu, cannot take what lies in the window, pays and takes two
 * diamonds, and the gold lies in the keeper's chest. Nothing is made or lost, and each sees the host's slots.
 */
final class TradePlay extends Script {
    private static final int GOLD = 266;
    private static final int DIAMOND = 264;
    private static final int CHEST = 54;
    private final Mate keeper;
    private final Mate buyer;
    private java.util.Map<String, Long> all;

    TradePlay(Host host, List<Mate> mates) {
        super(host, mates);
        keeper = mates.get(0);
        buyer = mates.get(1);
        then(this::floor);
        join(keeper, 0.5, -1.5);
        join(buyer, 0.5, 2.5);
        then(this::floor);
        rest(10);
        then(() -> {
            keeper.act("select 0");
            hold(keeper, 0, new ItemStack(block(), 1, 1));
            hold(keeper, 1, new ItemStack(GOLD, 8, 0));
            hold(keeper, 2, new ItemStack(DIAMOND, 1, 0));
            hold(buyer, 0, null);
            hold(buyer, 1, new ItemStack(GOLD, 20, 0));
        });
        rest(3);
        then(() -> keeper.act("use 0 " + (Y - 1) + " 0 1"));
        rest(5);
        then(() -> {
            world.setBlock(1, Y, 0, CHEST, 0);
            ((Inventory) host.world.getBlockEntity(1, Y, 0)).setItem(0, new ItemStack(DIAMOND, 5, 0));
            keeper.act("select 5");
            buyer.act("select 5");
            all = count();
            keeper.act("use 0 " + Y + " 0 1");
        });
        rest(4);
        then(() -> tell(keeper.act("screen").endsWith("GuiTradeOMatOpen"), "the keeper sees the keeper's menu: "
                + keeper.act("screen")));
        // the menu's four slots, the inventory's 27, then the hotbar
        click(keeper, 32, 0);
        click(keeper, 0, 0);
        click(keeper, 33, 0);
        click(keeper, 1, 0);
        then(() -> keeper.act("close"));
        rest(4);
        then(() -> buyer.act("use 0 " + Y + " 0 1"));
        rest(4);
        then(() -> tell(buyer.act("screen").endsWith("GuiTradeOMatClosed"), "the buyer sees the buyer's menu: "
                + buyer.act("screen")));
        click(buyer, 1, 0);
        then(() -> tell(buyer.player().inventory.getCursorItem() == null, "the buyer cannot take the diamond on show"));
        click(buyer, 32, 0);
        click(buyer, 2, 0);
        rest(10);
        then(() -> tell(is(slot(3), DIAMOND, 2) && is(slot(2), GOLD, 4), "twenty gold buy two diamonds and leave four: "
                + text(slot(3)) + ", " + text(slot(2))));
        click(buyer, 3, 0);
        click(buyer, 33, 0);
        click(buyer, 2, 0);
        click(buyer, 32, 0);
        then(() -> {
            String other = seesOther(buyer);
            tell(other == null, "the buyer sees the host's slots" + (other == null ? "" : ": " + other));
            buyer.act("close");
        });
        rest(4);
        then(() -> {
            tell(is(buyer.player().inventory.items[2], DIAMOND, 2) && is(buyer.player().inventory.items[1], GOLD, 4),
                    "the buyer holds " + text(buyer.player().inventory.items[2]) + " and "
                            + text(buyer.player().inventory.items[1]));
            Inventory chest = (Inventory) host.world.getBlockEntity(1, Y, 0);
            int gold = 0;
            int diamonds = 0;
            for (int i = 0; i < chest.getSize(); i++) {
                ItemStack stack = chest.getItem(i);
                gold += stack != null && stack.id == GOLD ? stack.size : 0;
                diamonds += stack != null && stack.id == DIAMOND ? stack.size : 0;
            }
            tell(gold == 16 && diamonds == 3, "the keeper's chest holds " + gold + " gold and " + diamonds + " diamonds");
            tell(changed(all, count()).isEmpty(), "nothing made or lost: " + changed(all, count()));
        });
    }

    private void click(Mate mate, int slot, int button) {
        then(() -> mate.act("click " + slot + " " + button + " false"));
        rest(2);
    }

    private ItemStack slot(int i) {
        BlockEntity mat = host.world.getBlockEntity(0, Y, 0);
        return mat instanceof Inventory ? ((Inventory) mat).getItem(i) : null;
    }

    private static void hold(Mate mate, int slot, ItemStack stack) {
        mate.player().inventory.items[slot] = stack;
    }

    private static boolean is(ItemStack stack, int id, int size) {
        return stack != null && stack.id == id && stack.size == size;
    }

    private static String text(ItemStack stack) {
        return HostedGame.text(HostedGame.triple(stack));
    }

    private static int block() {
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().endsWith("ic2.common.BlockPersonal")) {
                return block.id;
            }
        }
        throw new IllegalStateException("no trade-o-mat here");
    }

    private static void tell(boolean holds, String what) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
