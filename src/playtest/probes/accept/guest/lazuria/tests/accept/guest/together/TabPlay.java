package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * Tab held shows a guest who is online ({@code guests125 --play=tab}): itself, one in another world, one that comes later
 * and none that left; with the key up it shows nobody. On a LAN host ({@code --lan}) the host's own player is in the list.
 */
final class TabPlay extends Script {
    private final Mate a;
    private final Mate b;

    TabPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        rest(5);
        then(() -> shown("alone", a));
        join(b, 3.5, -1.5);
        rest(5);
        then(() -> shown("both here", a, b));
        then(() -> host.as(b.player(), () -> host.mc.changeDimension()));
        rest(40);
        then(() -> {
            check(b.name + " is in another world: " + b.player().dimension, b.player().dimension == -1);
            shown("one in the Nether", a, b);
        });
        then(b::leave);
        until(200, b::gone, () -> fail("tab: the host never let the guest go"));
        rest(5);
        then(() -> shown("the other left", a));
    }

    private void shown(String when, Mate... here) {
        for (Mate mate : here) {
            String up = mate.act("tab false");
            String down = mate.act("tab true");
            List<String> words = Arrays.asList(down.split("[|]"));
            boolean each = true;
            for (Mate other : mates) {
                each &= words.contains(other.name) == Arrays.asList(here).contains(other);
            }
            boolean owner = host.settings.dedicated() || words.contains(host.mc.player.name);
            List<String> without = Arrays.asList(up.split("[|]")); // the chat has their names within its lines
            check(when + ": " + mate.name + " is shown " + down + ", with the key up " + up, each && owner
                    && !without.contains(a.name) && !without.contains(b.name));
        }
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("tab: " + what);
        } else {
            fail("tab: " + what);
        }
    }
}
