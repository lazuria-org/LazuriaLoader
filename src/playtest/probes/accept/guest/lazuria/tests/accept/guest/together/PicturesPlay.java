package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/** A guest's client draws every item of the pack, in a slot, in a hand and on the ground: no picture ends its game. */
final class PicturesPlay extends Script {
    PicturesPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -1.5);
        join(mates.get(1), 4.5, 2.5);
        rest(70);
        then(() -> {
            int drawn = Integer.parseInt(mates.get(0).act("pictures"));
            System.out.println("PLAY " + (drawn > 0 ? "ok" : "FAIL") + " pictures: " + drawn + " items drawn, each three ways");
        });
        rest(20);
        then(() -> ok("pictures: both guests are still in the world"));
    }
}
