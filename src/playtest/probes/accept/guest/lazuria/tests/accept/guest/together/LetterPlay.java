package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * One guest writes another a letter with a stack in it and posts it at its own Forestry mailbox; the other takes it out
 * of its mailbox, reads it and takes the stack out. Every act is the guest's client's: the name and the text are typed.
 */
final class LetterPlay extends Script {
    private static final int MAILBOX = 208;
    private static final int BOX_META = 5;
    private static final int LETTER = 13373;
    private static final int STAMP = 13372;
    private static final int COBBLE = 4;
    private static final int STAMPS_END = 4;
    private static final String TEXT = "hello there";
    private final Mate a;
    private final Mate b;
    private Map<String, Long> before;

    LetterPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 4.5, -1.5);
        then(this::floor);
        then(() -> {
            placed(a, 0);
            placed(b, 4);
        });
        rest(20);
        then(this::write);
        rest(5);
        then(this::post);
        rest(40);
        then(this::fetch);
        rest(5);
        then(this::read);
    }

    private void placed(Mate mate, int x) {
        give(mate, 0, PackPlay.now(MAILBOX), BOX_META, 1);
        mate.act("use " + x + " " + (Y - 1) + " 0 1");
        check(mate.name + " places its mailbox", world.block(x, Y, 0) == PackPlay.now(MAILBOX));
    }

    private void give(Mate mate, int slot, int id, int meta, int count) {
        int[] item = {id, meta, count};
        mate.act("select " + slot);
        mate.act("hold " + HostedGame.text(item));
        mate.player().inventory.items[slot] = HostedGame.stack(item);
    }

    private void write() {
        give(a, 2, COBBLE, 0, 7);
        give(a, 1, PackPlay.now(STAMP), 3, 2);
        give(a, 0, PackPlay.now(LETTER), 0, 1);
        before = count();
        a.act("useitem");
        rest(5);
        then(() -> {
            check("the letter opens: " + a.act("menu"), a.act("menu").contains("ContainerLetter"));
            int stamps = slot(a, PackPlay.now(STAMP));
            int cobble = slot(a, COBBLE);
            a.act("click " + stamps + " 0 false");
            a.act("click 0 1 false");
            a.act("click " + stamps + " 0 false");
            a.act("click " + cobble + " 0 false");
            a.act("click " + STAMPS_END + " 0 false");
            a.act("mouse -46 -93 0");
            typed(a, b.name);
            a.act("mouse -75 -75 0");
            typed(a, TEXT);
            a.act("sample-screen");
            String other = seesOther(a); // the letter's own data is written as it closes
            System.out.println("PLAY note letter filled in, the guest sees " + (other == null ? "the host's" : "another "
                    + other));
            a.act("close");
        });
        rest(5);
        then(() -> same(a, "with the letter closed"));
    }

    private static void typed(Mate mate, String text) {
        for (char each : text.toCharArray()) {
            mate.act("type 0 " + (int) each);
        }
    }

    private void post() {
        ItemStack letter = a.player().inventory.items[0];
        System.out.println("PLAY note the letter holds " + (letter == null ? "nothing" : letter.id + ":"
                + letter.getMetadata() + " " + said(letter)));
        a.act("use 0 " + Y + " 0 1");
        rest(5);
        then(() -> {
            check("the mailbox takes the letter", a.player().inventory.items[0] == null);
            same(a, "after posting");
            a.act("close");
        });
    }

    private void fetch() {
        b.act("select 0");
        b.act("hold -");
        b.player().inventory.items[0] = null;
        b.act("use 4 " + Y + " 0 1");
        rest(5);
        then(() -> {
            int letter = slot(b, PackPlay.now(LETTER));
            check("the letter lies in the other's mailbox: " + b.act("menu"), letter >= 0);
            same(b, "at its mailbox");
            if (letter >= 0) {
                b.act("click " + letter + " 0 false"); // the mailbox moves nothing by a click with shift
                b.act("click " + (b.player().menu.slots.size() - 9) + " 0 false");
            }
            b.act("close");
        });
    }

    private void read() {
        for (int i = 0; i < 9; i++) {
            ItemStack stack = b.player().inventory.items[i];
            if (stack != null && stack.id == PackPlay.now(LETTER)) {
                b.act("select " + i);
            }
        }
        ItemStack held = b.player().inventory.getSelectedItem();
        check("the other holds the letter", held != null && held.id == PackPlay.now(LETTER));
        check("the letter still says what was typed", held != null && said(held).contains(TEXT));
        b.act("useitem");
        rest(5);
        then(() -> {
            int cobble = slot(b, COBBLE);
            check("the stack lies in the letter", cobble >= 0);
            same(b, "with the letter open");
            if (cobble >= 0) {
                b.act("click " + cobble + " 0 true");
            }
            b.act("close");
        });
        rest(5);
        then(() -> {
            same(b, "with the letter read");
            long cobble = 0;
            for (ItemStack stack : b.player().inventory.items) {
                cobble += stack != null && stack.id == COBBLE ? stack.size : 0;
            }
            check("the other has the 7 stones: " + cobble, cobble == 7);
            System.out.println("PLAY note items changed by " + changed(before, count()));
        });
    }

    private static String said(ItemStack letter) {
        return new String(Tags.saved(letter), java.nio.charset.StandardCharsets.ISO_8859_1).replaceAll("[^ -~]+", " ");
    }

    private static int slot(Mate mate, int id) {
        List<?> slots = mate.player().menu.slots;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack stack = ((InventorySlot) slots.get(i)).getItem();
            if (stack != null && stack.id == id) {
                return i;
            }
        }
        return -1;
    }

    private void same(Mate mate, String when) {
        String other = seesOther(mate);
        check(mate.name + " sees the host's items " + when + (other == null ? "" : ": " + other), other == null);
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("letter: " + what);
        } else {
            fail("letter: " + what);
        }
    }
}
