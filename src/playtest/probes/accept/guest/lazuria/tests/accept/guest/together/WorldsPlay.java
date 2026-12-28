package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.server.Realms;

/**
 * A guest comes back into the world ten times and goes to the Nether and back ten times, then stands a while: what its
 * client and its host still hold of the worlds before is for a look at their memory ({@code guests125 --play=worlds}).
 * With a mod's portal ({@code SAPI}) it also goes to that mod's dimension, which the host lets go once nobody is there.
 */
final class WorldsPlay extends Script {
    private static final int TIMES = 10;
    private static final int LET_GO = 700;
    private static final int LOOK = 2400;
    private final Mate a;

    WorldsPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(mates.get(1), 7.5, 7.5);
        join(a, 0.5, -1.5);
        for (int i = 0; i < TIMES; i++) {
            then(a::cut);
            until(200, a::gone, () -> fail("the host never let it go"));
            rest(5);
            join(a, 0.5, -1.5);
            rest(40);
        }
        then(() -> System.out.println("PLAY note came back " + TIMES + " times; " + worlds()));
        for (int i = 0; i < 2 * TIMES; i++) {
            trip(() -> host.mc.changeDimension(), 60);
        }
        then(() -> System.out.println("PLAY note to the Nether and back " + TIMES + " times; " + worlds()));
        String portal = System.getenv("WORLDS_PORTAL"); // a mod's dimension, by its number
        for (int i = 0; portal != null && i < 6; i++) {
            trip(() -> {
                try { // ShockAhPI gives the game itself this method
                    host.mc.getClass().getMethod("usePortal", int.class).invoke(host.mc, Integer.parseInt(portal));
                } catch (ReflectiveOperationException error) {
                    System.out.println("PLAY note no way to a mod's dimension: " + error + " " + error.getCause());
                }
            }, i % 2 == 0 ? 60 : LET_GO);
        }
        then(() -> System.out.println("PLAY note a mod's dimension " + portal + "; " + worlds()));
        rest(LET_GO);
        then(() -> {
            System.out.println("PLAY note look now; " + worlds());
            ok("the guest is in dimension " + a.player().dimension + ", health " + a.player().health);
        });
        rest(LOOK);
    }

    private void trip(Runnable through, int stays) {
        then(() -> {
            GuestPlayer p = a.player();
            p.health = 20;
            int from = p.dimension;
            // as a portal does it: its search for a place reads chunks nobody has loaded, and never ends in empty ones
            lazuria.multiplayer.game.world.ChunkResidency.loadingWhile(() -> host.as(p, through));
            if (a.player().dimension == from) {
                fail("the guest stays in dimension " + from);
            }
        });
        rest(stays);
    }

    private String worlds() {
        StringBuilder out = new StringBuilder("the host has");
        for (Realms.Realm realm : host.realms.all()) {
            out.append(' ').append(realm.world.dimension.id).append(':').append(realm.world.getChunkSource().getClass()
                    .getSimpleName()).append('@').append(Integer.toHexString(System.identityHashCode(realm.world)));
        }
        return out.append(", the guest is in ").append(a.player().dimension).toString();
    }
}
