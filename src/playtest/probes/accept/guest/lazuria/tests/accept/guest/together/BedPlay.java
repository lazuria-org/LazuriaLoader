package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * A guest lies down in a bed at night and leaves the host ({@code guests125 --play=bed}): it comes in again awake, takes a
 * step, and the guest that stayed sees it. Then it lies down once more and gets up by itself.
 */
final class BedPlay extends Script {
    private static final int BED = 26;
    private static final int HEAD = 8;
    private final Mate a;
    private final Mate b;

    BedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 4.5, 4.5);
        rest(70);
        for (int time = 1; time <= 2; time++) {
            boolean leaves = time == 1;
            then(() -> {
                host.world.setTime(host.world.getTime() / 24000 * 24000 + 18000);
                world.setBlock(0, Y, 0, BED, 0);
                world.setBlock(0, Y, 1, BED, HEAD);
                stand(a, 0.5, -1.5);
            });
            rest(20);
            then(() -> a.act("use 0 " + Y + " 0 1"));
            until(40, () -> a.player().isSleeping(), () -> fail("the guest does not lie down"));
            rest(20);
            then(() -> {
                if (leaves) {
                    a.leave();
                } else {
                    a.act("getup");
                }
            });
            rest(40);
            if (leaves) {
                then(() -> a.ask("join"));
                until(600, a::arrived, () -> fail("the guest that left asleep does not come in again: " + a.ask("why")));
                rest(60);
            }
            then(() -> {
                if (a.gone()) {
                    return;
                }
                if (a.player().isSleeping() || a.player().health <= 0) {
                    fail("it is not up: asleep " + a.player().isSleeping() + ", health " + a.player().health);
                }
                stand(a, 2.5, -1.5);
            });
            rest(20);
            then(() -> {
                String seen = b.act("entities");
                if (!a.gone() && !seen.contains("player:" + a.name)) {
                    fail("the other guest does not see it: " + seen);
                } else if (!a.gone()) {
                    ok(leaves ? "left asleep, it is back and up" : "it got up by itself");
                }
            });
        }
    }
}
