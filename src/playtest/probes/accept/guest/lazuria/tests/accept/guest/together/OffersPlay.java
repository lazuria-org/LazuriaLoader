package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * Two guests at a table each of Crafting Table II, which offers what its player's things can make in a list that is
 * rolled. Each sees its own offers, and what it clicks is what it gets, wherever its list stands.
 */
final class OffersPlay extends Script {
    private static final int OFFERS = 40;
    private static final int[][][] THINGS = {
        {{17, 0, 32}, {4, 0, 64}, {265, 0, 64}, {280, 0, 32}, {263, 0, 16}, {287, 0, 32}, {334, 0, 32}, {266, 0, 32}, {264, 0, 32}},
        {{12, 0, 32}, {337, 0, 32}, {35, 0, 16}, {348, 0, 16}}};

    OffersPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 4.5, -1.5);
        then(this::floor);
        rest(70);
        then(() -> {
            int id = table();
            for (int i = 0; i < 2; i++) {
                world.setBlock(4 * i, Y, 0, id, 0);
                for (int slot = 0; slot < THINGS[i].length; slot++) {
                    game(mates.get(i)).give(9 + slot, THINGS[i][slot]);
                }
            }
        });
        rest(20);
        for (int round = 0; round < 2; round++) {
            open(mates.get(0), 0);
            open(mates.get(1), 4);
            then(() -> {
                List<String> mine = offers(mates.get(0));
                List<String> others = offers(mates.get(1));
                System.out.println("PLAY note offers: " + mine + " | " + others);
                // sandstone is made of the second one's sand alone, an iron block of the first one's iron
                check("offers: each sees its own", others.contains("24:0*1") && !mine.contains("24:0*1")
                        && mine.contains("42:0*1") && !others.contains("42:0*1"));
            });
            pick(mates.get(0), "0", 0, false);
            pick(mates.get(1), "0", 1, false);
            pick(mates.get(0), "1", 6, false);
            pick(mates.get(0), "0.5", 11, false);
            pick(mates.get(1), "0", 2, false);
            pick(mates.get(0), "1", 3, true);
            then(() -> check("offers: what was made took what it is made of", lost()));
            for (Mate mate : mates) {
                then(() -> mate.act("close"));
            }
            rest(10);
        }
    }

    /** Of the cobble and the iron the first one was given, some is gone: nothing here was made of nothing. */
    private boolean lost() {
        return held(mates.get(0), "4:0") + held(mates.get(0), "265:0") < 128;
    }

    private HostedGame game(Mate mate) {
        return new HostedGame(host, mate);
    }

    private void open(Mate mate, int x) {
        then(() -> {
            game(mate).hold(null);
            mate.act("use " + x + " " + Y + " 0 2");
            mate.act("declare");
        });
        rest(10);
    }

    private static List<String> offers(Mate mate) {
        return java.util.Arrays.asList(mate.act("slots").split(" ")).subList(0, OFFERS);
    }

    /** Rolls its list, clicks an offer there and lays what it got into its bag. */
    private void pick(Mate mate, String roll, int slot, boolean all) {
        String[] wanted = {null, null};
        then(() -> {
            mate.act("roll " + roll);
            int from = slot;
            while (all && single(offers(mate).get(from))) {
                from++;
            }
            wanted[0] = offers(mate).get(from);
            wanted[1] = wanted[0].contains("*") ? wanted[0].substring(0, wanted[0].indexOf('*')) : "nothing";
            wanted[0] = held(mate, wanted[1]) + "";
            mate.act("click " + from + " 0 " + all);
        });
        rest(10);
        then(() -> {
            String cursor = HostedGame.text(HostedGame.triple(mate.player().inventory.getCursorItem()));
            String what = "offers: " + mate.name + " clicks " + wanted[1] + " in its list at " + roll + (all ? ", all of it" : "");
            check(what + " and gets it: " + (all ? "its bag" : cursor), !wanted[1].equals("nothing")
                    && (all ? held(mate, wanted[1]) > Integer.parseInt(wanted[0]) : cursor.startsWith(wanted[1] + "*")));
            String other = seesOther(mate);
            check(what + ", and sees what the host has: " + other, other == null);
            mate.act("click -999 0 false");
        });
        rest(5);
    }

    /** The mod makes no more than one at a time of what does not stack: asked for all of it, it makes none. */
    private static boolean single(String offer) {
        return offer.contains(":") && net.minecraft.item.Item.BY_ID[Integer.parseInt(offer.substring(0, offer.indexOf(':')))]
                .getMaxStackSize() == 1;
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok(what);
        } else {
            System.out.println("PLAY FAIL " + what);
        }
    }

    private static int held(Mate mate, String kind) {
        int count = 0;
        for (net.minecraft.item.ItemStack stack : mate.player().inventory.items) {
            count += stack != null && HostedGame.text(HostedGame.triple(stack)).startsWith(kind + "*") ? stack.size : 0;
        }
        return count;
    }

    private static int table() {
        for (int id = 1; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] != null && Block.BY_ID[id].getClass().getSimpleName().equals("BlockCraftingTableII")) {
                return id;
            }
        }
        throw new IllegalStateException("the pack has no Crafting Table II");
    }
}
