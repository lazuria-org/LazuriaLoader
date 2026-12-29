package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.player.PlayerEntity;

/**
 * A guest with an Aerbunny on its head ({@code guests125 --play=bunny}): both guests see it there, also one that comes
 * later; its carrier falls slowly and unhurt, leaps on a cloud of it with the jump key held, and is not taken for flying;
 * set down, it is down for both. On a LAN host ({@code --lan}) the host's own player falls beside it as in single player,
 * and a guest's fall is as long.
 */
final class BunnyPlay extends Script {
    private static final int HIGH = 24;
    private static final int JUMP = 57;
    private static final int WELL = 100;
    private final Mate a;
    private final Mate b;
    private MobEntity bunny;
    private int alone;
    private int slow;
    private int owners;
    private int leaps;

    BunnyPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(this::floor);
        rest(70);
        fall("with nothing on its head", ticks -> alone = ticks, false);
        then(() -> spawn(0.5, 0.5));
        rest(5);
        then(() -> a.act("interact " + bunny.x + " " + (bunny.y + 0.2) + " " + bunny.z));
        rest(5);
        then(() -> {
            check("the bunny is on " + a.name + "'s head, on the host", bunny.vehicle == a.player());
            seen("taken up", a.player().networkId);
        });
        fall("with a bunny on its head", ticks -> slow = ticks, false);
        then(() -> check("the fall of " + HIGH + " blocks took " + alone + " ticks alone and " + slow + " with the bunny",
                slow > alone * 3 / 2));
        fall("with a bunny on its head and the jump key held", ticks -> { }, true);
        then(() -> check("it leapt " + leaps + " times on the way", leaps > 0));
        then(b::leave);
        until(200, b::gone, () -> fail("bunny: the host never let the guest go"));
        rest(5);
        join(b, 3.5, -1.5);
        rest(20);
        then(() -> seen("the other came back", a.player().networkId));
        then(() -> a.act("interact " + bunny.x + " " + (bunny.y + 0.2) + " " + bunny.z));
        rest(40);
        then(() -> {
            check("set down it rides nothing, on the host", bunny.vehicle == null);
            seen("set down", 0);
        });
        if (Boolean.getBoolean("accept.lan")) {
            owner();
        }
    }

    private void spawn(double x, double z) {
        world.spawn("Aerbunny", x, Y, z);
        for (Object each : host.world.entities) {
            bunny = each.getClass().getName().equals("EntityAerbunny") && ((Entity) each).vehicle == null && !((Entity) each).removed
                    ? (MobEntity) each : bunny;
        }
        if (bunny == null) {
            throw new IllegalStateException("this pack has no Aerbunny");
        }
    }

    /** The host's own player, whose game is single player's, falls as far with a bunny of its own. */
    private void owner() {
        PlayerEntity owner = host.mc.player;
        int[] ticks = {0};
        then(() -> {
            bunny.remove();
            owner.setPosition(-2.5, Y + 1.62, -1.5);
        });
        rest(10);
        then(() -> {
            spawn(-2.5, 0.5);
            bunny.interact(owner);
        });
        rest(5);
        then(() -> {
            check("the host's own player has a bunny on its head", bunny.vehicle == owner);
            owner.health = 20;
            owner.setPosition(-2.5, Y + 1.62 + HIGH, -1.5);
            owner.velocityY = 0;
        });
        until(600, () -> {
            ticks[0]++;
            return owner.onGround && ticks[0] > 5;
        }, () -> fail("bunny: the host's own player never came down, it is at " + owner.x + "," + owner.y
                + "," + owner.z + " by " + owner.velocityY + ", screen " + host.mc.screen + ", removed " + owner.removed));
        then(() -> {
            owners = ticks[0];
            check("the host's own player fell " + owners + " ticks with a bunny, health " + owner.health + ", the guest " + slow,
                    Math.abs(owners - slow) <= 6);
        });
    }

    private void fall(String how, java.util.function.IntConsumer took, boolean jump) {
        int[] ticks = {0};
        double[] last = {0};
        then(() -> {
            a.player().health = WELL; // the fall with nothing on its head would kill it
            new HostedGame(host, a).teleport(0.5, Y + HIGH, -1.5, 0.0F, 30.0F);
            last[0] = Y + HIGH;
            leaps = 0;
        });
        rest(3);
        then(() -> a.act("key " + JUMP + " " + jump));
        until(600, () -> {
            ticks[0]++;
            double y = a.player().y;
            leaps += y > last[0] + 0.01 ? 1 : 0;
            last[0] = y;
            return y <= Y + 0.01 && ticks[0] > 5;
        }, () -> fail("bunny: " + a.name + " " + how + " never came down, it is at " + a.player().y));
        then(() -> {
            a.act("key " + JUMP + " false");
            took.accept(ticks[0]);
            System.out.println("PLAY note bunny: " + a.name + " " + how + " fell " + ticks[0] + " ticks, health "
                    + a.player().health + ", rose in " + leaps + " of them");
        });
        rest(10);
        then(() -> {
            check(how + " it lost " + (WELL - a.player().health) + " of its health", bunny == null
                    ? a.player().health < WELL - 10 : a.player().health == WELL);
        });
    }

    private void seen(String when, int vehicle) {
        String should = vehicle == 0 ? "rides nothing" : "rides " + vehicle;
        for (Mate mate : mates) {
            String is = mate.act("rides " + bunny.networkId);
            check(when + ": to " + mate.name + " it " + is + ", on the host it " + should, is.equals(should));
        }
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("bunny: " + what);
        } else {
            fail("bunny: " + what);
        }
    }
}
