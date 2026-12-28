package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.item.ItemStack;

/**
 * One guest names a Forestry trade station and stocks it: a diamond for eight cobblestones. The other writes it a letter
 * with the stones in it, posts it at its own mailbox and gets the diamond by the same mail, and the first finds the
 * stones in the station. Every act is the guest's client's.
 */
final class MailTradePlay extends MailScript {
    private static final int MILL = 208;
    private static final int TRADER = 6;
    private static final int BOX = 5;
    private static final int DIAMOND = 264;
    private static final int PAPER = 339;
    private static final String NAME = "gems";
    private static final int GOOD = 0;
    private static final int PRICE = 1;
    private static final int STAMPS = 5;
    private static final int SHEETS = 9;
    private static final int STOCK = 15;
    private final Mate a;
    private final Mate b;
    private Map<String, Long> before;

    MailTradePlay(Host host, List<Mate> mates) {
        super(host, mates, "trade");
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 4.5, -1.5);
        then(this::floor);
        then(() -> {
            placed(a, 0, TRADER);
            placed(b, 4, BOX);
        });
        rest(20);
        then(this::name);
        rest(20);
        then(this::stock);
        rest(20);
        then(this::order);
        rest(5);
        then(this::post);
        rest(60);
        then(this::fetch);
        rest(5);
        then(this::sold);
    }

    private void placed(Mate mate, int x, int meta) {
        give(mate, 0, PackPlay.now(MILL), meta, 1);
        mate.act("use " + x + " " + (Y - 1) + " 0 1");
        check(mate.name + " places its block", world.block(x, Y, 0) == PackPlay.now(MILL));
    }

    private void name() {
        give(a, 0, 280, 0, 1);
        a.act("use 0 " + Y + " 0 1");
        rest(5);
        then(() -> {
            check("the station asks its name: " + a.act("menu"), a.act("menu").contains("ContainerTradeName"));
            a.act("mouse -34 1 0");
            typed(a, NAME);
            a.act("type 28 13");
        });
        rest(20);
        then(() -> a.act("close"));
    }

    private void stock() {
        give(a, 1, DIAMOND, 0, 5);
        give(a, 2, COBBLE, 0, 8);
        give(a, 3, PackPlay.now(STAMP), 1, 8); // a station pays its answer with stamps that fit the postage
        give(a, 4, PAPER, 0, 16);
        before = count();
        a.act("use 0 " + Y + " 0 1");
        rest(5);
        then(() -> {
            check("the named station opens: " + a.act("menu"), a.act("menu").contains("ContainerTrader"));
            int stock = slot(a, DIAMOND);
            a.act("click " + stock + " 0 false");
            a.act("click " + GOOD + " 1 false");
            a.act("click " + STOCK + " 0 false");
            int cobble = slot(a, COBBLE);
            a.act("click " + cobble + " 0 false");
            a.act("click " + PRICE + " 0 false");
            int stamps = slot(a, PackPlay.now(STAMP));
            a.act("click " + stamps + " 0 false");
            a.act("click " + STAMPS + " 0 false");
            int paper = slot(a, PAPER);
            a.act("click " + paper + " 0 false");
            a.act("click " + SHEETS + " 0 false");
        });
        rest(10);
        then(() -> {
            System.out.println("PLAY note the station: " + lies(a));
            same(a, "with the station stocked");
            a.act("close");
        });
    }

    private void order() {
        give(b, 2, COBBLE, 0, 8);
        give(b, 1, PackPlay.now(STAMP), 1, 4);
        give(b, 0, PackPlay.now(LETTER), 0, 1);
        b.act("useitem");
        rest(5);
        then(() -> {
            int stamps = slot(b, PackPlay.now(STAMP));
            int cobble = slot(b, COBBLE);
            b.act("click " + stamps + " 0 false");
            b.act("click 0 0 false");
            b.act("click " + stamps + " 0 false");
            b.act("click " + cobble + " 0 false");
            b.act("click " + STAMPS_END + " 0 false");
            b.act("mouse -76 -94 0"); // to a trade station, not to a player
            b.act("mouse -46 -93 0");
            typed(b, NAME);
            b.act("mouse -75 -20 0");
        });
        rest(20);
        then(() -> {
            b.act("sample-screen");
            b.act("close");
        });
        rest(5);
        then(() -> same(b, "with the order closed"));
    }

    private void post() {
        ItemStack letter = b.player().inventory.items[0];
        System.out.println("PLAY note the order: " + (letter == null ? "nothing" : said(letter) + " to "
                + addressed(letter)));
        b.act("use 4 " + Y + " 0 1");
        rest(5);
        then(() -> {
            System.out.println("PLAY note the guest is told: " + b.act("chat"));
            check("the mailbox takes the order", b.player().inventory.items[0] == null);
            same(b, "after posting");
            b.act("close");
        });
    }

    /** 1 for a player, 0 for a trade station, or the reverse: what the letter keeps of whom it goes to. */
    private static String addressed(ItemStack letter) {
        net.minecraft.nbt.NbtCompound data = new net.minecraft.nbt.NbtCompound();
        letter.writeNbt(data);
        net.minecraft.nbt.NbtCompound to = data.getCompound("tag").getCompound("RC0");
        StringBuilder out = new StringBuilder();
        for (Object part : to.getValues()) {
            out.append(((net.minecraft.nbt.NbtElement) part).getName()).append('=').append(part).append(' ');
        }
        return out.toString();
    }

    private void fetch() {
        b.act("select 0");
        b.act("hold -");
        b.player().inventory.items[0] = null;
        b.act("use 4 " + Y + " 0 1");
        rest(5);
        then(() -> {
            int letter = slot(b, PackPlay.now(LETTER));
            check("the station's answer lies in the mailbox: " + b.act("menu"), letter >= 0);
            if (letter >= 0) {
                b.act("click " + letter + " 0 false");
                b.act("click " + (b.player().menu.slots.size() - 9) + " 0 false");
            }
            b.act("close");
        });
        rest(5);
        then(() -> b.act("useitem"));
        rest(5);
        then(() -> {
            int diamond = slot(b, DIAMOND);
            check("the diamond lies in the answer: " + b.act("menu"), diamond >= 0);
            same(b, "with the answer open");
            if (diamond >= 0) {
                b.act("click " + diamond + " 0 true");
            }
            b.act("close");
        });
    }

    private void sold() {
        a.act("use 0 " + Y + " 0 1");
        rest(5);
        then(() -> {
            String menu = lies(a);
            same(a, "with the station open after the sale");
            System.out.println("PLAY note the station after: " + menu);
            a.act("close");
            long diamonds = 0;
            for (ItemStack stack : b.player().inventory.items) {
                diamonds += stack != null && stack.id == DIAMOND ? stack.size : 0;
            }
            check("the other has one diamond: " + diamonds, diamonds == 1);
            System.out.println("PLAY note items changed by " + changed(before, count()));
        });
    }
}
