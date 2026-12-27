package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.item.ItemStack;

/**
 * A guest is placed far off, its old chunks go, and it comes back, three times (rule {@code chunks.keep-player}): the
 * host's world still ticks it, a slot the host changes shows on its client, a chest it opens fills under its eyes, and
 * it and the guest that stayed see each other and the cart between them, there and back.
 */
final class FarPlay extends Script {
    private static final int FAR = 700;
    private static final int COBBLESTONE = 4;
    private final Mate a;
    private final Mate b;

    FarPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 0.5, 4.5);
        then(() -> {
            floor();
            world.setBlock(0, Y, 0, 54, 0);
            world.setBlock(3, Y, 0, 66, 0);
            world.spawn("Minecart", 3.5, Y + 0.5, 0.5);
        });
        rest(10);
        then(() -> stand(a, 6.5, -1.5));
        rest(5);
        then(() -> stand(a, 0.5, -1.5));
        rest(5);
        then(() -> look("before it goes"));
        for (int trip = 1; trip <= 3; trip++) {
            int n = trip;
            for (int tick = 0; tick < 60; tick++) {
                then(() -> stand(a, FAR * n, FAR));
                rest(1);
            }
            then(() -> {
                present("away, trip " + n);
                String place = "player:" + a.name + "@0,-2"; // where it stood
                if (b.act("entities").contains(place)) {
                    fail("trip " + n + ": " + b.name + " still sees " + a.name + " where it stood");
                }
                stand(a, 0.5, -1.5);
            });
            until(600, () -> a.act("loaded 0 0 0").equals("true"), () -> fail("trip " + n + ": no chunks on the return"));
            rest(40);
            then(() -> {
                if (!b.act("entities").contains("player:" + a.name)) {
                    // the official tracker works a player's watchers out by the last place sent, before it sends the new
                    // one, and again only once it moved 4 blocks: Beta's own server hides a teleported player too
                    System.out.println("PLAY note trip " + n + ": " + b.name + " does not see " + a.name
                            + " until it walks 4 blocks");
                }
                stand(a, 6.5, -1.5);
            });
            rest(5);
            then(() -> stand(a, 0.5, -1.5));
            rest(5);
            then(() -> look("back, trip " + n));
        }
    }

    private void present(String when) {
        if (host.world.entities.contains(a.player())) {
            ok(when + ": the host's world has the guest");
        } else {
            fail(when + ": the guest is out of the host's world");
        }
    }

    private void look(String when) {
        present(when);
        String seenByA = a.act("entities");
        String seenByB = b.act("entities");
        check(when + ": the cart is seen by both", seenByA.contains("@3,0") && seenByB.contains("@3,0"));
        check(when + ": it sees the other guest", seenByA.contains("player:" + b.name));
        check(when + ": the other guest sees it", seenByB.contains("player:" + a.name));
        a.player().inventory.items[5] = new ItemStack(COBBLESTONE, 7, 0);
        rest(3);
        then(() -> {
            check(when + ": a slot the host fills shows", seesOther(a) == null);
            a.player().inventory.items[5] = null;
            a.act("select 0");
            a.act("use 0 " + Y + " 0 1");
        });
        rest(3);
        then(() -> {
            check(when + ": the chest opens", !a.act("screen").isEmpty());
            ((ChestBlockEntity) host.world.getBlockEntity(0, Y, 0)).setItem(4, new ItemStack(COBBLESTONE, 9, 0));
        });
        rest(3);
        then(() -> {
            String other = seesOther(a);
            check(when + ": the open chest fills under its eyes" + (other == null ? "" : ": " + other), other == null);
            ((ChestBlockEntity) host.world.getBlockEntity(0, Y, 0)).setItem(4, null);
            a.act("close");
        });
        rest(3);
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
