package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/** What the plays with Forestry's mail share: things in hand, slots by what lies in them, words typed. */
abstract class MailScript extends Script {
    static final int LETTER = 13373;
    static final int STAMP = 13372;
    static final int COBBLE = 4;
    static final int STAMPS_END = 4;
    private final String play;

    MailScript(Host host, List<Mate> mates, String play) {
        super(host, mates);
        this.play = play;
    }

    final void give(Mate mate, int slot, int id, int meta, int count) {
        int[] item = {id, meta, count};
        mate.act("select " + slot);
        mate.act("hold " + HostedGame.text(item));
        mate.player().inventory.items[slot] = HostedGame.stack(item);
    }

    static void typed(Mate mate, String text) {
        for (char each : text.toCharArray()) {
            mate.act("type 0 " + (int) each);
        }
    }

    static String said(ItemStack letter) {
        return new String(Tags.saved(letter), java.nio.charset.StandardCharsets.ISO_8859_1).replaceAll("[^ -~]+", " ");
    }

    /** What lies in the open menu: each slot that holds a stack. */
    static String lies(Mate mate) {
        StringBuilder out = new StringBuilder();
        List<?> slots = mate.player().menu.slots;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
            out.append(stack == null ? "" : i + "=" + HostedGame.text(HostedGame.triple(stack)) + " ");
        }
        return out.toString();
    }

    static int slot(Mate mate, int id) {
        List<?> slots = mate.player().menu.slots;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
            if (stack != null && stack.id == id) {
                return i;
            }
        }
        return -1;
    }

    final void same(Mate mate, String when) {
        String other = seesOther(mate);
        check(mate.name + " sees the host's items " + when + (other == null ? "" : ": " + other), other == null);
    }

    final void check(String what, boolean holds) {
        if (holds) {
            ok(play + ": " + what);
        } else {
            fail(play + ": " + what);
        }
    }
}
