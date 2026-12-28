package lazuria.tests.accept.guest.together.evening;

import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;

/**
 * Two teleporters 80 blocks apart set to one frequency in their screens: each player stands on one and comes out on the
 * other, both ways. They are charged in their display tick, while nobody stands on either.
 */
final class TeleporterLeg implements Leg {
    private static final int Y = Workshop.Y;
    /** Blue and red have one name; these are their numbers. */
    private static final String BLUE = "3069:0";
    private static final String RED = "3072:0";
    private static final int[] NEAR = {19, Y, 12};
    private static final int[] FAR = {19, Y, 92};
    private static final int TRAVEL = 200;
    /** Until a player has the land it was put on. */
    private static final int LAND = 60;
    /** Eleven display ticks of the two take some 40 ticks, by chance. */
    private static final int CHARGE = 200;

    @Override
    public String name() {
        return "teleporter";
    }

    @Override
    public void build(Workshop w) {
        w.h.then(() -> { // level ground for the far one
            for (int x = FAR[0] - 5; x < FAR[0] + 5; x++) {
                for (int z = FAR[2] - 6; z < FAR[2] + 6; z++) {
                    w.h.scene(x, Y - 1, z, 1, 0);
                    for (int y = Y; y < Y + 4; y++) {
                        w.h.scene(x, y, z, 0, 0);
                    }
                }
            }
        });
        w.make(BLUE, 1);
        w.make(RED, 1);
        w.stand(16.5, 14.5);
        w.set(BLUE, NEAR[0], Y, NEAR[2]);
        w.stand(16.5, 90.5);
        w.h.rest(LAND);
        w.set(RED, FAR[0], Y, FAR[2]);
        for (int[] pad : new int[][] {NEAR, FAR}) {
            w.h.then(() -> w.h.stand(Workshop.BUILDER, 16.5, Y, pad[2] + 0.5));
            w.h.rest(LAND);
            w.h.then(() -> w.open(Workshop.BUILDER, pad));
            w.h.rest(3);
            w.h.then(() -> w.h.act(Workshop.BUILDER, "button 0")); // the next frequency
            w.h.rest(3);
            w.h.then(() -> w.h.act(Workshop.BUILDER, "close"));
            w.h.rest(5);
        }
        travel(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(16.5, 14.5);
        w.h.rest(20);
        travel(w);
    }

    private static void travel(Workshop w) {
        w.h.then(() -> {
            if (frequency(w, NEAR) != frequency(w, FAR) || frequency(w, NEAR) < 0) {
                w.h.fail("the teleporters are set to " + frequency(w, NEAR) + " and " + frequency(w, FAR));
            }
        });
        for (int guest : new int[] {Workshop.OTHER, Workshop.BUILDER}) {
            trip(w, guest, NEAR, FAR);
            trip(w, guest, FAR, NEAR);
        }
    }

    private static void trip(Workshop w, int guest, int[] from, int[] to) {
        w.h.then(() -> w.h.stand(guest, 16.5, Y, from[2] + 0.5));
        w.h.rest(CHARGE);
        w.h.then(() -> w.h.stand(guest, from[0] + 0.5, Y + 0.25, from[2] + 0.5));
        w.h.until(TRAVEL, () -> there(w.h.player(guest), to), () -> w.h.fail("guest " + guest + " on the teleporter at z " + from[2]
                + " is at " + w.h.player(guest).x + " " + w.h.player(guest).z + " after " + TRAVEL + " ticks"));
        w.h.rest(10);
        w.h.then(() -> {
            String own = w.h.act(guest, "where");
            if (there(w.h.player(guest), to)) {
                w.h.ok("teleporter: guest " + guest + " went from z " + from[2] + " to " + to[2] + ", its client says " + own);
            }
            w.h.stand(guest, 16.5, Y, to[2] + 0.5); // whoever stands on one keeps all from being charged
        });
    }

    private static boolean there(PlayerEntity player, int[] pad) {
        return Math.abs(player.x - pad[0] - 0.5) < 1.5 && Math.abs(player.z - pad[2] - 0.5) < 1.5;
    }

    private static int frequency(Workshop w, int[] pad) {
        NbtCompound data = new NbtCompound();
        w.h.world().getBlockEntity(pad[0], pad[1], pad[2]).writeNbt(data);
        return data.getInt("Current");
    }
}
