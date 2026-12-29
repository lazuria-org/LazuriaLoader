package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * Two guests at one block with a screen of its mod's own (RedPower's sorting machine, its computer's display): what one
 * clicks or types there, the other sees, in its world and on the same screen it has open. The blocks are RedPower's
 * numbers alone in the game.
 */
final class WatchedPlay extends Script {
    private static final String SORTER = "sorting machine";
    private static final String DISPLAY = "display";
    private final HostedGame a;
    private final HostedGame b;

    WatchedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = new HostedGame(host, mates.get(0));
        b = new HostedGame(host, mates.get(1));
        then(this::floor);
        join(mates.get(0), 0.5, -2.5);
        join(mates.get(1), 3.5, -2.5);
        then(this::floor);
        sorter();
        computer();
    }

    private void by(HostedGame guest, int x, int y, int z, int side, int id, int damage) {
        then(() -> {
            guest.hold(id == 0 ? null : new int[] {id, damage, 1});
            guest.use(x, y, z, side);
        });
        rest(2);
    }

    private void sorter() {
        by(a, 0, Y - 1, 0, 1, own(150), 5);
        by(b, 0, Y, 0, 2, 0, 0);
        by(a, 0, Y, 0, 2, 0, 0);
        then(() -> screens(SORTER, "GuiSorter"));
        then(() -> {
            a.mouse(-74, -13, 0); // the mode
            a.mouse(-55, 4, 0); // the first column's colour, twice
            a.mouse(-55, 4, 0);
        });
        rest(10);
        then(() -> seen(SORTER, "one guest's clicks", 0, "b:mode", "1"));
        then(() -> seen(SORTER, "one guest's clicks", 0, "a:cols", "0200000000000000"));
        then(() -> b.mouse(-74, -13, 0));
        rest(10);
        then(() -> seen(SORTER, "the other's click", 0, "b:mode", "2"));
        then(this::closed);
        then(this::floor);
    }

    private void computer() {
        by(a, 0, Y - 1, 1, 1, own(148), 0);
        by(a, 0, Y, 1, 1, own(148), 1);
        by(a, 0, Y - 1, 0, 1, own(149), 1);
        by(a, 1, Y - 1, 0, 1, own(149), 0);
        by(a, -1, Y - 1, 0, 1, own(149), 2);
        by(a, 0, Y - 1, -1, 1, own(136), 1280);
        by(a, 1, Y - 1, -1, 1, own(150), 6);
        then(() -> world.put(1, Y, -1, 1, new int[] {own(1328), 1, 1}));
        by(a, -1, Y, 0, 2, own(1333), 1);
        rest(40);
        by(b, 1, Y, 0, 2, 0, 0);
        by(a, 0, Y, 0, 2, 0, 0);
        then(() -> {
            a.mouse(-22, 56, 0); // reset
            a.mouse(-22, 30, 0); // start
            a.closeScreen();
        });
        by(a, 1, Y, 0, 2, 0, 0);
        then(() -> screens(DISPLAY, "GuiDisplay"));
        rest(200);
        then(() -> type(a, "2 3 + .\r"));
        until(300, () -> text().contains(". 5"), () -> { });
        rest(10);
        then(() -> wrote("what one guest typed", "5"));
        then(() -> type(b, "7 7 * .\r"));
        until(300, () -> text().contains(". 49"), () -> { });
        rest(10);
        then(() -> wrote("what the other typed", "49"));
        then(this::closed);
    }

    private static void type(HostedGame guest, String text) {
        for (char each : text.toCharArray()) {
            guest.typeKey(each == '\r' ? 28 : 0, each);
        }
    }

    private void closed() {
        a.closeScreen();
        b.closeScreen();
    }

    private void screens(String block, String screen) {
        for (Mate mate : mates) {
            String open = mate.act("screen");
            if (!open.endsWith(screen)) {
                fail(block + ": " + mate.name + " has " + (open.isEmpty() ? "no screen" : open) + " open");
                return;
            }
        }
        ok(block + ": both guests have its screen open");
    }

    /** The host's value is the one wanted, and each guest's world and open screen show the host's. */
    private void seen(String block, String what, int x, String key, String wanted) {
        String held = Saved.value(host.world.getBlockEntity(x, Y, 0), key);
        if (wanted != null && !held.equals(wanted)) {
            fail(block + ": " + what + ": the host holds " + key + "=" + held + ", not " + wanted);
            return;
        }
        for (Mate mate : mates) {
            String world = mate.act("saved " + x + " " + Y + " 0 " + key);
            String screen = mate.act("drawn " + key);
            if (!world.equals(held) || !screen.equals(held)) {
                fail(block + ": " + what + ": " + key + " is " + held + ", in " + mate.name + "'s world " + world
                        + ", on its screen " + screen);
                return;
            }
        }
        ok(block + ": " + what + ": both see " + key + (held.length() > 40 ? "" : "=" + held));
    }

    /** The display's text on the host holds the answer, and both guests see that text. */
    private void wrote(String what, String answer) {
        if (!text().contains(". " + answer)) {
            fail(DISPLAY + ": " + what + ": no answer " + answer + " in: " + text().replaceAll(" +", " "));
            return;
        }
        seen(DISPLAY, what, 1, "a:fb", null);
    }

    /** What the display shows, as the host holds it. */
    private String text() {
        String held = Saved.value(host.world.getBlockEntity(1, Y, 0), "a:fb");
        StringBuilder text = new StringBuilder();
        for (int i = 0; i + 1 < held.length(); i += 2) {
            text.append((char) Integer.parseInt(held.substring(i, i + 2), 16));
        }
        return text.toString();
    }
}
