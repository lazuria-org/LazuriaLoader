package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;

/**
 * A guest that leaves in a bad place comes back to one it can get out of: once from inside solid stone, where it
 * suffocates after its return, and once dead already. Each time its screen offers the way back to life, it takes it, and
 * then it stands, walks and is seen by the guest that stayed.
 */
final class StuckPlay extends Script {
    private final Mate a;
    private final Mate b;

    StuckPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 4.5);
        then(this::floor);
        rest(70);
        comesBack("from inside stone", () -> {
            for (int x = -3; x <= 3; x++) { // too thick for its client to push it out
                for (int z = -5; z <= 1; z++) {
                    for (int y = Y; y < Y + 4; y++) {
                        world.setBlock(x, y, z, 1, 0);
                    }
                }
            }
        });
        comesBack("dead", () -> a.player().takeDamage(null, 1000));
    }

    private void comesBack(String how, Act before) {
        then(() -> {
            stand(a, 0.5, -1.5);
            a.player().health = 20;
        });
        rest(10);
        then(before);
        rest(3);
        then(a::leave);
        until(200, a::gone, () -> fail(how + ": it did not leave"));
        rest(40);
        then(() -> a.ask("join"));
        until(1200, a::arrived, () -> {
            throw new IllegalStateException(how + ": " + a.name + " did not come in again");
        });
        until(1200, () -> a.ask("dead").equals("true"),
                () -> fail(how + ": no way back to life is offered: " + a.ask("why") + ", health "
                        + a.player().health));
        rest(1300); // it takes its time: the host ends a connection it read nothing from for 1200
        then(() -> tell(!a.gone(), how + ": it is still in the world after a minute on that screen"));
        then(() -> a.act("respawn"));
        until(300, () -> a.player().health > 0 && !a.player().removed, () -> fail(how + ": it did not come back to life"));
        rest(20);
        then(this::floor);
        until(600, () -> {
            stand(a, 0.5, -1.5);
            return a.act("loaded 0 0 0").equals("true");
        }, () -> fail(how + ": no chunks after its return to life"));
        rest(40);
        then(() -> {
            tell(a.act("screen").isEmpty() && a.player().health > 0 && Math.abs(a.player().y - Y) < 0.1,
                    how + ": it stands with health " + a.player().health + " at " + (a.player().y - Y));
            a.act("key 17 true");
        });
        rest(35);
        then(() -> {
            a.act("key 17 false");
            tell(a.player().z > -1.0, how + ": it walks, to " + a.player().z);
            // a player that was far off, at the world's spawn, shows as it moves (host-contract.md, "Entities")
            tell(b.act("entities").contains("player:" + a.name), how + ": the other guest sees it: " + b.act("entities")
                    + "; " + a.act("entities"));
        });
        rest(10);
    }

    private static void tell(boolean holds, String what) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
