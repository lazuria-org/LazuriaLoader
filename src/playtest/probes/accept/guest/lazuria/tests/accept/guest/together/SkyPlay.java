package lazuria.tests.accept.guest.together;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.world.World;

/**
 * The Aether's sun stands still for who has not beaten its last boss, and goes on for who has ({@code guests125
 * --play=sky}). One guest of each kind is there, at a time that is night by the moving sun: each sees its own sky without
 * a jump, the host's world has one sky all the while, whoever of them came first, acts or leaves, and time goes on tick by
 * tick there and at home.
 */
final class SkyPlay extends Script {
    private static final int AETHER = 3;
    private static final long NIGHT = 74000L;
    private static final int LOOK = 200;
    private final Mate a;
    private final Mate b;
    private final Map<Integer, Integer> hosts = new TreeMap<>();

    SkyPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(this::floor);
        then(() -> goes(a));
        stays(20, a);
        then(() -> goes(b));
        stays(60, a, b);
        then(() -> {
            a.player().world.setTime(NIGHT);
            check("both are in one world", a.player().world == b.player().world && a.player().dimension == AETHER);
        });
        stays(30, a, b);
        look("neither has beaten the boss");
        then(() -> host.as(a.player(), () -> a.player().incrementStat(
                (net.minecraft.stat.Stat) GiftPlay.constant("AetherAchievements", "defeatGold"), 1)));
        stays(30, a, b);
        look("the one that came first has");
        then(() -> host.as(b.player(), () -> b.player().dropItem(new net.minecraft.item.ItemStack(4, 1, 0), false)));
        then(a::leave);
        until(200, a::gone, () -> fail("sky: the host never let the guest go"));
        rest(20);
        then(() -> check("the host's world has one sky all the while, how dark in how many ticks: " + hosts, hosts.size() == 1));
    }

    private void goes(Mate mate) {
        host.as(mate.player(), () -> {
            try {
                Class.forName("DimensionBase").getMethod("usePortal", int.class).invoke(null, AETHER);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
    }

    private void stays(int ticks, Mate... those) {
        for (int i = 0; i < ticks; i++) {
            then(() -> java.util.Arrays.asList(those).forEach(this::stays));
            rest(1);
        }
    }

    /** On a place made level there: who falls off the Aether is home again. */
    private void stays(Mate mate) {
        mate.player().health = 20;
        JourneyPlay.level(mate.player());
        new HostedGame(host, mate).stand(mate == a ? 0.5 : 3.5, Y, -1.5, 0.0F, 30.0F);
    }

    private void look(String when) {
        float[][] suns = new float[2][LOOK];
        String[] dark = new String[2];
        long[] times = new long[2];
        World[] worlds = new World[2];
        then(() -> {
            worlds[0] = a.player().world;
            worlds[1] = host.world;
            for (int i = 0; i < 2; i++) {
                times[i] = worlds[i].getTime();
            }
        });
        for (int tick = 0; tick < LOOK; tick++) {
            int at = tick;
            then(() -> {
                hosts.merge(worlds[0].ambientDarkness, 1, Integer::sum);
                for (int i = 0; i < 2; i++) {
                    String[] sky = mates.get(i).act("sky").split(" ");
                    suns[i][at] = Float.parseFloat(sky[0]);
                    dark[i] = sky[1] + ", " + (Boolean.parseBoolean(sky[2]) ? "it has" : "it has not") + " beaten the boss, in "
                            + sky[3];
                    stays(mates.get(i));
                }
            });
            rest(1);
        }
        then(() -> {
            for (int i = 0; i < 2; i++) {
                float most = 0;
                for (int tick = 1; tick < LOOK; tick++) {
                    float step = Math.abs(suns[i][tick] - suns[i][tick - 1]);
                    most = Math.max(most, Math.min(step, 1 - step));
                }
                check(when + ": to " + mates.get(i).name + " the sun goes from " + suns[i][0] + " to " + suns[i][LOOK - 1] + ", "
                        + most + " in a tick at most, and it is dark by " + dark[i], most < 0.001F);
                long went = worlds[i].getTime() - times[i];
                check(when + ": the time of " + worlds[i].dimension.getClass().getSimpleName() + " went on by " + went + " in "
                        + LOOK + " ticks", Math.abs(went - LOOK) <= 1);
            }
            System.out.println("PLAY note sky: " + when + ", the host's Aether is dark by " + worlds[0].ambientDarkness);
        });
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("sky: " + what);
        } else {
            fail("sky: " + what);
        }
    }
}
