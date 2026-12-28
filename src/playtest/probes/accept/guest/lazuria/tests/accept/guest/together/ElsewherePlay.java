package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;

/**
 * A mod sends a guest to another dimension by itself, not through a portal the game ticks ({@code guests125
 * --play=elsewhere}): to the Nether and to each dimension of a ShockAhPI mod, from a place whose other side nobody has
 * loaded, and back; and it falls out of the Aether. The search for a place to arrive must end: on a dedicated host an
 * unloaded chunk reads as air, and a search that looks for ground there stood the host still for good.
 */
final class ElsewherePlay extends Script {
    private static final int LONGEST = 60_000;
    private static final int AETHER = 3;
    /** So often to the Nether: a building of a mod's stood over one portal in six while not all the chunks about it were made. */
    private static final int NETHER = 6;
    private final Mate a;
    private int far = 2000;
    private long slowest;

    ElsewherePlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(mates.get(1), 7.5, 7.5);
        join(a, 0.5, -1.5);
        rest(20);
        then(() -> {
            for (int i = 1; i <= NETHER; i++) {
                trip("the Nether, " + i, -1, () -> host.mc.changeDimension(), () -> host.mc.changeDimension());
            }
            for (int number : new java.util.LinkedHashSet<>(dimensions())) {
                trip("dimension " + number, number, () -> use(number), () -> use(0));
            }
            if (dimensions().contains(AETHER)) {
                away();
                go("the Aether, to fall out of it", AETHER, () -> use(AETHER));
                then(() -> new HostedGame(host, a).teleport(a.player().x, -20, a.player().z, 0.0F, 30.0F));
                until(100, () -> a.player().dimension == 0, () -> fail("fell out of the Aether, and is still in dimension "
                        + a.player().dimension + " at y " + a.player().y));
                arrived("fell out of the Aether", 0, false);
            }
            then(() -> ok("the longest trip took the host " + slowest + " ms"));
            then(() -> {
                String selves = a.act("selves");
                if (selves.equals("0")) {
                    ok("the guest's world lists no player it was before a trip");
                } else {
                    fail("the guest's world still lists " + selves + " players it was before a trip");
                }
            });
        });
    }

    private static List<Integer> dimensions() {
        List<Integer> out = new ArrayList<>();
        try {
            for (Object each : (List<?>) Class.forName("DimensionBase").getField("list").get(null)) {
                int number = each.getClass().getField("number").getInt(each);
                if (number != 0 && number != -1) {
                    out.add(number);
                }
            }
        } catch (ReflectiveOperationException none) {
            System.out.println("PLAY note no mod with dimensions of its own: " + none);
        }
        return out;
    }

    private static void use(int number) {
        try {
            Class.forName("DimensionBase").getMethod("usePortal", int.class).invoke(null, number);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private void trip(String name, int number, Runnable there, Runnable back) {
        away();
        go(name, number, there);
        go("back from " + name, 0, back);
    }

    /** To a place of its own, far from any the guest was at. */
    private void away() {
        then(() -> far += 1200);
        for (int i = 0; i < 40; i++) { // held where it is: a fall from there would kill it
            then(() -> new HostedGame(host, a).teleport(far + 0.5, 120, 0.5, 0.0F, 30.0F));
            rest(1);
        }
    }

    private void go(String name, int number, Runnable through) {
        then(() -> {
            GuestPlayer p = a.player();
            p.health = 20;
            p.fallDistance = 0.0F;
            long at = System.nanoTime();
            boolean[] over = {false};
            Thread game = Thread.currentThread();
            Thread watch = new Thread(() -> {
                try {
                    Thread.sleep(LONGEST);
                } catch (InterruptedException done) {
                    return;
                }
                if (!over[0]) {
                    fail(name + ": the host stands still, at");
                    for (StackTraceElement line : game.getStackTrace()) {
                        System.out.println("PLAY note   " + line);
                    }
                    System.out.flush();
                    Runtime.getRuntime().halt(7);
                }
            });
            watch.setDaemon(true);
            watch.start();
            host.as(p, through); // as a mod's tick or item does it: no portal, so nothing loads for it
            over[0] = true;
            watch.interrupt();
            long took = (System.nanoTime() - at) / 1_000_000;
            slowest = Math.max(slowest, took);
            System.out.println("PLAY note " + name + " took the host " + took + " ms; it arrives in " + column());
        });
        arrived(name, number, true);
    }

    /** The blocks from under the guest to over its head, and how many portal blocks of the game's are about it. */
    private String column() {
        GuestPlayer p = a.player();
        int x = (int) Math.floor(p.x);
        int y = (int) Math.floor(p.y);
        int z = (int) Math.floor(p.z);
        StringBuilder out = new StringBuilder(p.x + "," + p.y + "," + p.z + " blocks");
        for (int i = -2; i < 4; i++) {
            out.append(' ').append(p.world.getBlock(x, y + i, z));
        }
        java.util.Map<Integer, Integer> about = new java.util.TreeMap<>();
        for (int i = 0; i < 9 * 9 * 9; i++) {
            about.merge(p.world.getBlock(x - 4 + i % 9, y - 4 + i / 9 % 9, z - 4 + i / 81), 1, Integer::sum);
        }
        return out + ", about it " + about;
    }

    private void arrived(String name, int number, boolean portal) {
        rest(30); // it arrives in a portal, which takes it away again after 80 ticks
        then(() -> {
            GuestPlayer p = a.player();
            System.out.println("PLAY note " + name + ": it now stands in " + column());
            String at = "dimension " + p.dimension + " at " + (int) p.x + "," + (int) p.y + "," + (int) p.z + " health "
                    + p.health + ", its client " + a.act("dimension") + " " + a.act("where");
            boolean holds = p.dimension == number && p.health > 0 && p.world.players.contains(p)
                    && a.act("dimension").equals(String.valueOf(p.world.dimension.id)); // the Aether's calls itself 1
            int feet = p.world.getBlock((int) Math.floor(p.x), (int) Math.floor(p.y), (int) Math.floor(p.z));
            if (portal && (feet == 0 || net.minecraft.block.Block.BY_ID[feet].material.isSolid())) {
                fail(name + ": no portal stands where it arrived");
            }
            int doubles = 0;
            for (Object each : p.world.players) {
                doubles += each == p ? 1 : 0;
            }
            if (holds && doubles == 1) {
                ok(name + ": " + at);
            } else {
                fail(name + ": " + at + ", " + doubles + " times in its world's players");
            }
        });
    }
}
