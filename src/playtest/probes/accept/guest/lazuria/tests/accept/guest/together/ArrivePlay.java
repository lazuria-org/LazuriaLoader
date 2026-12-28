package lazuria.tests.accept.guest.together;

import java.io.File;
import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.util.math.Vec3i;

/**
 * A guest comes into the world for the first time, thirty times, at a spawn far from the floor, and is placed on the
 * floor as soon as its client has a chunk of it: it stands there alive and whole, and its client agrees.
 */
final class ArrivePlay extends Script {
    private static final int TIMES = 30;
    private final Mate a;
    private int whole;

    ArrivePlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        System.out.println("PLAY note the world's own spawn is " + host.world.getSpawnPoint().x + "," + host.world.getSpawnPoint().z
                + ", the floor's chunks loaded with no guest: " + (host.world.getChunkSource().hasChunk(0, 0)
                && host.world.getChunkSource().hasChunk(0, -1)));
        host.world.setSpawnPoint(new Vec3i(-128, 70, -233));
        then(this::floor);
        join(mates.get(1), 7.5, 7.5);
        for (int i = 0; i < TIMES; i++) {
            int n = i;
            then(() -> a.ask("join"));
            until(2400, a::arrived, () -> {
                throw new IllegalStateException(a.name + " did not come in");
            });
            int[] ticks = {0};
            until(1200, () -> {
                stand(a, 0.5, -1.5);
                ticks[0]++;
                return a.act("loaded 0 0 0").equals("true");
            }, () -> fail(n + ": no chunk"));
            then(() -> System.out.println("PLAY note " + n + ": the chunk at 0,0 after " + ticks[0] + " ticks, the one it stands in "
                    + a.act("loaded 0 0 -2")));
            rest(45);
            then(() -> {
                GuestPlayer p = a.player();
                String at = p.x + "," + p.y + "," + p.z + " health " + p.health + "; its client " + a.act("where");
                if (p.health == 20 && p.y > Y - 1) {
                    whole++;
                } else {
                    fail(n + ": the host has it at " + at);
                }
                a.cut();
            });
            until(200, a::gone, () -> fail(n + ": the host never let it go"));
            rest(3);
            then(() -> {
                File file = new File(host.settings.gameDir.toFile(), "saves/world/players/" + a.name + ".dat");
                if (!file.delete()) {
                    fail("no file to take away: " + file);
                }
            });
        }
        then(() -> {
            if (whole == TIMES) {
                ok(whole + " arrivals, alive and whole");
            }
        });
    }
}
