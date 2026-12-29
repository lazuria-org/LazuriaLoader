package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.util.math.Vec3i;

/**
 * A guest sets the world's spawn with Single Player Commands' {@code /setspawn} ({@code guests125 --play=compass}): its
 * compass, the other guest's and that of one that comes later point there.
 */
final class CompassPlay extends Script {
    private final Mate a;
    private final Mate b;

    CompassPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(() -> {
            points("as they came in", a);
            points("as they came in", b);
            a.act("say /setspawn 40 100 -60");
        });
        rest(5);
        then(() -> {
            Vec3i spawn = host.world.getSpawnPoint();
            check("the world's spawn is where the guest set it: " + text(spawn), text(spawn).equals("40,100,-60"));
            System.out.println("PLAY note compass: the guest is answered " + a.act("chat"));
            points("set by a guest", a);
            points("set by the other", b);
        });
        then(b::leave);
        until(200, b::gone, () -> fail("compass: the host never let the guest go"));
        rest(5);
        then(() -> b.ask("join"));
        until(2400, b::arrived, () -> fail("compass: " + b.name + " did not come back"));
        rest(5);
        then(() -> points("come back", b));
    }

    private static String text(Vec3i place) {
        return place.x + "," + place.y + "," + place.z;
    }

    private void points(String when, Mate mate) {
        String there = mate.act("compass");
        check(when + ": the compass of " + mate.name + " points to " + there + ", the spawn is " + text(host.world.getSpawnPoint()),
                there.equals(text(host.world.getSpawnPoint())));
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("compass: " + what);
        } else {
            fail("compass: " + what);
        }
    }
}
