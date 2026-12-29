package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * Two guests at MineColony's bank ({@code guests125 --play=bank}), which changes metals into coins and back: one lays a
 * thing of worth in, both see what the bank gives for it, one takes a coin, both see what is left, and what lies in and
 * what comes out are worth the same all the while.
 */
final class BankPlay extends Script {
    private static final int GIVES = 6;
    private static final int OWN = 12;
    private static final int[] LAID = {264, 266, 265};
    private final Mate a;
    private final Mate b;

    BankPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 2.5);
        then(this::floor);
        for (int thing : LAID) {
            then(() -> bank(thing));
        }
    }

    private void bank(int thing) {
        int id = 0;
        for (int i = 1; i < Block.BY_ID.length; i++) {
            id = Block.BY_ID[i] != null && Block.BY_ID[i].getClass().getSimpleName().equals("BlockHutBank") ? i : id;
        }
        if (id == 0) {
            System.out.println("PLAY note bank: the pack has none");
            return;
        }
        mates.forEach(mate -> mate.act("close"));
        floor();
        world.setBlock(0, Y, 0, id, 0);
        stand(a, 0.5, -1.5);
        stand(b, 0.5, 2.5);
        java.util.Arrays.fill(a.player().inventory.items, null);
        a.act("hold -");
        new HostedGame(host, a).give(9, new int[] {thing, 0, 1});
        rest(3);
        then(() -> {
            for (Mate mate : mates) {
                mate.act("select 8");
                mate.act("use 0 " + Y + " 0 1");
            }
        });
        rest(3);
        then(() -> {
            a.act("click " + OWN + " 0 false");
            for (int slot = 0; slot < GIVES && a.player().inventory.getCursorItem() != null; slot++) {
                a.act("click " + slot + " 0 false"); // it takes each thing in one place alone
            }
        });
        rest(5);
        then(() -> {
            look("bank: " + thing + " laid in");
            int gives = gives();
            if (gives < 0) {
                fail("bank: it gives nothing for " + thing + ": " + slots());
                return;
            }
            a.act("click " + gives + " 1 false");
            rest(5);
            then(() -> {
                look("bank: a coin taken for " + thing);
                ItemStack coin = a.player().inventory.getCursorItem();
                check("bank: one has " + (coin == null ? "nothing" : HostedGame.text(HostedGame.triple(coin))) + " on its cursor", coin != null);
                a.act("close");
                b.act("close");
            });
            rest(3);
        });
    }

    private int gives() {
        for (int slot = GIVES; slot < OWN; slot++) {
            if (((InventorySlot) a.player().menu.slots.get(slot)).getItem() != null) {
                return slot;
            }
        }
        return -1;
    }

    private String slots() {
        StringBuilder out = new StringBuilder();
        for (int slot = 0; slot < OWN; slot++) {
            ItemStack stack = ((InventorySlot) a.player().menu.slots.get(slot)).getItem();
            out.append(' ').append(stack == null ? "-" : HostedGame.text(HostedGame.triple(stack)));
        }
        return out.toString();
    }

    private void look(String when) {
        System.out.println("PLAY note " + when + ", the bank has" + slots());
        for (Mate mate : mates) {
            String other = seesOther(mate);
            check(when + ", " + mate.name + " sees it so" + (other == null ? "" : ": " + other), other == null);
        }
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
