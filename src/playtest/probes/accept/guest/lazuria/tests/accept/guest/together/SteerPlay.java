package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * Two guests on the deck of a Zeppelin's ship ({@code guests125 --play=steer}): one starts it and flies it up, forward,
 * round and down with the mod's keys, and lands it; then the other does. Each sees the ship where the host has it and stays
 * on deck. One that stands beside the ship presses the keys in vain.
 */
final class SteerPlay extends Script {
    private static final int CONTROLLER = 195;
    private static final int UP = Y + 2;
    private static final double EYES = 1.62;
    private final Mate a;
    private final Mate b;
    private double[] last;
    private double worst;
    /** How far from the ship's middle each stands as a course begins. */
    private final double[] stood = new double[2];

    SteerPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -3.5);
        join(b, 4.5, -5.5);
        rest(70);
        flight(a, b);
        flight(b, a);
    }

    private void flight(Mate pilot, Mate other) {
        String who = pilot.name + " at the keys";
        then(() -> {
            for (Object each : new ArrayList<Object>(host.world.entities)) {
                if (!(each instanceof PlayerEntity)) {
                    ((Entity) each).remove();
                }
            }
            floor();
            stand(pilot, 0.5, -4.5);
            stand(other, 4.5, -5.5);
            for (int x = -2; x <= 2; x++) {
                for (int z = -1; z <= 1; z++) {
                    world.setBlock(x, UP, z, 5, 0);
                }
            }
            hand(pilot, CONTROLLER);
            pilot.act("use 0 " + UP + " -1 2");
            hand(pilot, 0);
        });
        rest(5);
        then(() -> {
            if (world.block(0, UP, -2) != CONTROLLER) {
                fail("steer: " + who + ": no controller stands, but " + world.block(0, UP, -2));
            }
            pilot.act("use 0 " + UP + " -2 2");
        });
        rest(10);
        then(() -> keys(other, "ascend", 4)); // it stands beside the ship
        rest(20);
        then(() -> check("steer: " + other.name + " beside the ship presses in vain", Math.abs(ship().y - UP - 0.5) < 0.01));
        then(() -> {
            new HostedGame(host, pilot).teleport(0.5, UP + 1.01, 0.5, 0.0F, 30.0F);
            new HostedGame(host, other).teleport(-1.0, UP + 1.01, 0.5, 0.0F, 30.0F);
        });
        rest(20);
        course(pilot, who + ", up", "ascend", 3, (from, to) -> to[1] - from[1] > 1);
        course(pilot, who + ", forward", "increaseSpeed", 3, (from, to) -> Math.hypot(to[0] - from[0], to[2] - from[2]) > 1);
        course(pilot, who + ", turning left", "rotateLeft", 2, (from, to) -> Math.abs(to[3] - from[3]) > 5);
        course(pilot, who + ", turning right", "rotateRight", 2, (from, to) -> Math.abs(to[3] - from[3]) > 5);
        then(() -> keys(pilot, "align", 1));
        rest(10);
        course(pilot, who + ", back", "decreaseSpeed", 3, (from, to) -> Math.hypot(to[0] - from[0], to[2] - from[2]) > 1);
        course(pilot, who + ", down", "descend", 2, (from, to) -> from[1] - to[1] > 0.7);
        rest(10);
        then(() -> {
            Entity ship = ship();
            pilot.act("interact " + ship.x + " " + ship.y + " " + ship.z);
        });
        rest(30);
        then(() -> {
            int planks = 0;
            int seen = 0;
            for (int y = UP - 4; y < UP + 12; y++) {
                String[] shown = pilot.act("blocks -24 " + y + " -24 24").split(" ");
                String[] others = other.act("blocks -24 " + y + " -24 24").split(" ");
                for (int i = 0, x = -24; x <= 24; x++) {
                    for (int z = -24; z <= 24; z++, i++) {
                        if (world.block(x, y, z) == 5) {
                            planks++;
                            seen += shown[i].startsWith("5:") && others[i].startsWith("5:") ? 1 : 0;
                        }
                    }
                }
            }
            check("steer: " + who + ", landed: " + planks + " planks stand, " + seen + " for both guests", planks == 15 && seen == 15
                    && host.world.entities.stream().noneMatch(e -> e.getClass().getName().startsWith("Zeppelin.")));
        });
        then(() -> { // what landed elsewhere than the floor goes
            for (int x = -24; x <= 24; x++) {
                for (int y = UP - 4; y < UP + 12; y++) {
                    for (int z = -24; z <= 24; z++) {
                        if (world.block(x, y, z) == 5 || world.block(x, y, z) == CONTROLLER) {
                            world.setBlock(x, y, z, 0, 0);
                        }
                    }
                }
            }
        });
        rest(5);
    }

    private interface Moves {
        boolean so(double[] from, double[] to);
    }

    /** Presses the key, watches both guests for two seconds, and stops the ship. */
    private void course(Mate pilot, String what, String key, int times, Moves moves) {
        then(() -> {
            last = place(ship());
            worst = 0;
            for (Mate mate : mates) {
                stood[mates.indexOf(mate)] = away(mate, last);
            }
            keys(pilot, key, times);
        });
        for (int i = 0; i < 8; i++) {
            rest(5);
            then(() -> {
                for (Mate mate : mates) {
                    watch(mate, what);
                }
            });
        }
        then(() -> {
            double[] now = place(ship());
            check("steer: " + what + ": from " + text(last) + " to " + text(now) + ", the guests off by " + (float) worst
                    + " at most", moves.so(last, now) && worst < 1);
            keys(pilot, "stop", 1);
        });
        rest(10);
    }

    /** How far the guest has the ship, and itself, from where the host has them, and whether it is still on deck. */
    private void watch(Mate mate, String what) {
        double[] ship = place(ship());
        String[] seen = mate.act("controller").split(",");
        if (seen.length < 3) {
            fail("steer: " + what + ": " + mate.name + " sees no ship");
            return;
        }
        String[] own = mate.act("where").split(" ")[0].split(",");
        double[] foot = {Double.parseDouble(own[0]), Double.parseDouble(own[1]) - EYES, Double.parseDouble(own[2])};
        for (int i = 0; i < 3; i++) {
            worst = Math.max(worst, Math.abs(Double.parseDouble(seen[i]) - ship[i]));
        }
        worst = Math.max(worst, Math.max(Math.abs(foot[0] - mate.player().x), Math.max(Math.abs(foot[1] - mate.player().y),
                Math.abs(foot[2] - mate.player().z))));
        if (Math.abs(foot[1] - ship[1] - 0.5) > 1 || Math.abs(away(mate, ship) - stood[mates.indexOf(mate)]) > 1) {
            fail("steer: " + what + ": " + mate.name + " is off the deck, at " + text(foot) + ", the ship at " + text(ship));
        }
    }

    private static double away(Mate mate, double[] ship) {
        return Math.hypot(mate.player().x - ship[0], mate.player().z - ship[2]);
    }

    private static double[] place(Entity ship) {
        return new double[] {ship.x, ship.y, ship.z, ship.yaw};
    }

    private static String text(double[] at) {
        StringBuilder out = new StringBuilder();
        for (double each : at) {
            out.append(out.length() == 0 ? "" : ",").append(Math.round(each * 100) / 100.0);
        }
        return out.toString();
    }

    private Entity ship() {
        for (Object each : host.world.entities) {
            if (each.getClass().getName().equals("Zeppelin.MasterCraftEntity")) {
                return (Entity) each;
            }
        }
        throw new IllegalStateException("no ship flies");
    }

    private static void keys(Mate mate, String key, int times) {
        for (int i = 0; i < times; i++) {
            mate.act("ship-key " + key);
        }
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok(what);
        } else {
            fail(what);
        }
    }

    private static void hand(Mate mate, int id) {
        mate.act("select 0");
        mate.act("hold " + (id == 0 ? "-" : id + ":0*1"));
        mate.player().inventory.items[0] = id == 0 ? null : HostedGame.stack(new int[] {id, 0, 1});
    }
}
