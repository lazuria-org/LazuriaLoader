package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Random;
import lazuria.multiplayer.game.server.Host;

/**
 * A guest is placed 400 to 800 blocks off and comes back ({@code guests125 --play=travel}), 40 times: how many ticks its
 * client is without the ground it comes back to. The official server sends a chunk a move, 121 of them at a view of 5.
 */
final class TravelPlay extends Script {
    private static final int TRIPS = 40;
    private static final int LATE = 250;
    private final Mate a;
    private final Random random = new Random(Long.getLong("accept.seed", 1));
    private int late;
    private int most;
    private int waited;

    TravelPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        for (int i = 0; i < mates.size(); i++) {
            join(mates.get(i), 0.5, i * 3 - 1.5);
        }
        rest(60);
        for (int trip = 1; trip <= TRIPS; trip++) {
            int n = trip;
            then(() -> trip(n));
        }
        then(() -> {
            if (late == 0) {
                ok(TRIPS + " trips, the longest wait " + most + " ticks");
            }
        });
    }

    private void trip(int n) {
        int away = n % 4 == 0 ? 80 : random.nextInt(6); // back at once, or after it looked about
        int x = 400 + random.nextInt(400);
        int z = 400 + random.nextInt(400);
        for (int tick = 0; tick <= away; tick++) { // held where it is: a fall from there would kill it
            then(() -> new HostedGame(host, a).teleport(x + 0.5, 120, z + 0.5, 0.0F, 30.0F));
            rest(1);
        }
        then(() -> stand(a, 0.5, -1.5));
        then(() -> waited = 0);
        back(n, away);
    }

    /** Every corner of the view and its middle, a tick at a time. */
    private void back(int n, int away) {
        rest(1);
        then(() -> {
            int view = host.settings.viewDistance * 16 - 16;
            boolean there = true;
            for (int x = -view; x <= view; x += view) {
                for (int z = -view; z <= view; z += view) {
                    there &= a.act("loaded " + x + " 0 " + z).equals("true");
                }
            }
            waited++;
            if (waited % 100 == 0 && !there) {
                System.out.println("PLAY note trip " + n + ", " + waited + " ticks: " + a.player().guest.view.state()
                        + ", its place " + a.player().x + " " + a.player().y + " " + a.player().z + ", away " + away
                        + ", health " + a.player().health);
            }
            if (there) {
                most = Math.max(most, waited);
                System.out.println("PLAY note trip " + n + ": the ground is there after " + waited + " ticks, away " + away);
                late += waited > LATE ? 1 : 0;
                if (waited > LATE) {
                    fail("trip " + n + ": " + waited + " ticks without the ground");
                }
            } else if (waited < 1500) {
                back(n, away);
            } else {
                late++;
                fail("trip " + n + ": the ground never came");
            }
        });
    }
}
