package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;

/**
 * More Creeps rewards the first evil snowman a player slays, as it is struck, and the first preacher, as its body goes some
 * ticks later, with confetti and a sound, and asks the game's statistics whether it was the first ({@code guests125
 * --play=reached}). Each of two guests slays several of both and is rewarded once for each.
 */
final class ReachedPlay extends Script {
    private static final int SWORD = 276;
    private static final int LOG = 17;
    private static final String[][] SLAIN = {{"CREEPSEntityEvilSnowman", "achievesnow"}, {"CREEPSEntityPreacher", "achievegotohell"}};
    private final Mate a;
    private final Mate b;

    ReachedPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(this::floor);
        then(() -> world.drop(0.5, Y + 0.5, -1.5, new int[] {LOG, 0, 1}));
        rest(60);
        then(() -> {
            // the inventory it builds on is the client's own to count, and no host hears of it
            int times = a.player().guest.stats.get(net.minecraft.stat.achievement.Achievements.GET_LOG);
            if (times == 1) {
                ok("reached: " + a.name + " picked a log up, and the host counts it");
            } else {
                fail("reached: " + a.name + " picked a log up, and the host counts " + times);
            }
        });
        for (String[] each : SLAIN) {
            for (int time = 1; time <= 3; time++) {
                slay(a, each[0]);
                slay(b, each[0]);
                int slain = time;
                then(() -> {
                    rewarded(a, each, slain);
                    rewarded(b, each, slain);
                });
            }
        }
    }

    private void slay(Mate mate, String type) {
        MobEntity[] prey = new MobEntity[1];
        double x = mate == a ? 0.5 : 3.5;
        then(() -> {
            for (Object each : host.world.entities.toArray()) {
                if (each instanceof MobEntity && !(each instanceof net.minecraft.entity.mob.player.PlayerEntity)) {
                    ((Entity) each).remove();
                }
            }
            floor();
            stand(a, 0.5, -1.5);
            stand(b, 3.5, -1.5);
            mate.player().health = 20;
            mate.act("hold " + SWORD + ":0*1");
            mate.player().inventory.items[mate.player().inventory.selectedSlot] = new net.minecraft.item.ItemStack(SWORD, 1, 0);
            try {
                prey[0] = (MobEntity) Class.forName(type).getConstructor(net.minecraft.world.World.class).newInstance(host.world);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
            prey[0].setPositionAndAngles(x, Y, 0.2, 0.0F, 0.0F);
            host.world.addEntity(prey[0]);
        });
        until(200, () -> { // a preacher lifts who stands before it, and heals
            if (prey[0].removed || prey[0].health <= 0) {
                return true;
            }
            stand(mate, x, -1.5);
            prey[0].setPosition(x, Y, 0.2);
            prey[0].health = 1;
            mate.act("attack " + x + " " + (Y + 0.5) + " 0.2");
            return false;
        }, () -> fail("reached: " + mate.name + " did not slay its " + type + ", it has " + prey[0].health));
        rest(40);
    }

    private void rewarded(Mate mate, String[] each, int slain) {
        int times = mate.player().guest.stats.get((net.minecraft.stat.Stat) GiftPlay.constant("mod_MoreCreepsAndWeirdos", each[1]));
        String what = "reached: " + mate.name + " slew " + slain + " of " + each[0] + " and was rewarded " + times + " times";
        if (times == 1) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
