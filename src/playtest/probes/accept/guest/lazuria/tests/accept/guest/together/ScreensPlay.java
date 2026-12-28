package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.TreeSet;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;

/**
 * Two guests with the screen of one machine open (rule {@code menus.host-screen}), for each block of
 * {@code accept.machines} whose screen was not seen yet: the host keeps a screen for each; every button is pressed by
 * the one that stays after the other closed; then one leaves with its screen open and the other dies with it. The
 * host's screens must be gone each time. The runner also fails the play on a line of the host's log that says a screen
 * failed on it.
 */
final class ScreensPlay extends Script {
    private final Mate a;
    private final Mate b;
    private final TreeSet<String> seen = new TreeSet<>();
    private String at;

    ScreensPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 2.5);
        then(this::floor);
        rest(70); // a new player takes no damage for its first 60 ticks
        for (String block : System.getProperty("accept.machines").split(",")) {
            String[] f = block.split(":");
            then(() -> {
                if (!unheld(PackPlay.now(Integer.parseInt(f[0])), Integer.parseInt(f[1]))) {
                    machine(PackPlay.now(Integer.parseInt(f[0])), Integer.parseInt(f[1]));
                }
            });
        }
        then(() -> System.out.println("PLAY note " + seen.size() + " screens: " + seen));
    }

    private boolean many;

    private void machine(int id, int meta) {
        a.act("close");
        b.act("close");
        if (many) { // the rest of the machine before it
            floor();
        }
        world.setBlock(0, Y, 0, 0, 0);
        stand(a, 0.5, -1.5);
        stand(b, 0.5, 2.5);
        int[] item = {id, meta, 1}; // by hand: a machine keeps its owner's name, and a mailbox has none to open without
        a.act("select 0");
        a.act("hold " + HostedGame.text(item));
        a.player().inventory.items[0] = HostedGame.stack(item);
        a.act("use 0 " + (Y - 1) + " 0 1");
        if (world.block(0, Y, 0) != id) {
            world.setBlock(0, Y, 0, id, meta);
        }
        many = structure(id, meta);
        if (many) {
            stand(b, 0.5, 4.5); // the machine stands where it stood
            rest(40);
        }
        rest(5);
        then(() -> use(a));
        rest(3);
        then(() -> {
            String screen = a.act("screen");
            if (screen.isEmpty() && a.hostScreen() != null) {
                fail(id + ":" + meta + ": the host opened " + a.hostScreen().getClass().getName() + ", the guest nothing");
            } else if (screen.isEmpty()) {
                System.out.println("PLAY note " + id + ":" + meta + " opens no screen");
            }
            if (screen.isEmpty() || !seen.add(screen)) {
                return;
            }
            at = id + ":" + meta + " " + screen;
            use(b);
            rest(3);
            then(() -> together(screen));
        });
    }

    private static void use(Mate mate) {
        mate.act("select 8");
        mate.act("use 0 " + Y + " 0 1");
    }

    private void check(String what, boolean holds) {
        if (holds) {
            ok(at + ": " + what);
        } else {
            fail(at + ": " + what);
        }
    }

    private void together(String screen) {
        if (a.hostScreen() == null && b.hostScreen() == null) {
            System.out.println("PLAY note " + at + " is no 1.2.5 mod's: the host keeps none");
            return;
        }
        check("the host keeps one for each guest", a.hostScreen() != null && b.hostScreen() != null
                && a.hostScreen() != b.hostScreen() && a.hostScreen().getClass().getName().equals(screen));
        a.act("close");
        rest(3);
        then(() -> {
            check("one closes, the other's stays", a.hostScreen() == null && b.hostScreen() != null
                    && b.act("screen").equals(screen));
            for (int button = 0; button < 40; button++) {
                b.act("button " + button);
                if (b.hostScreen() == null) {
                    break; // the button closed the screen, or opened another
                }
            }
            b.act("sample-screen");
        });
        rest(3);
        then(() -> {
            String other = seesOther(b);
            check("after its buttons the guest sees the host's slots" + (other == null ? "" : ": " + other), other == null);
            b.act("close");
            use(a);
            use(b);
        });
        rest(3);
        then(() -> {
            b.player().takeDamage(null, 1000);
            check("dead with it open, the host lets it go", b.hostScreen() == null);
            a.leave();
        });
        until(200, a::gone, () -> fail(at + ": the host never let the guest go"));
        rest(3);
        then(() -> {
            check("gone with it open, the host lets it go", a.hostScreen() == null);
            b.act("respawn");
        });
        until(200, () -> b.player().health > 0, () -> fail(at + ": the guest did not come back to life"));
        join(a, 0.5, -1.5);
        then(() -> {
            stand(b, 0.5, 2.5);
            floor();
        });
        rest(70);
    }
}
