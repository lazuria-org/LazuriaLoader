package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What the Aether gives who comes there first, a book of lore and a cloud parachute ({@code guests125 --play=gifts}): each
 * guest gets one of both, once, whatever the game of the host's own player has reached, and none again as it stays, as
 * it comes back, or as the host was started again.
 */
final class GiftPlay extends Script {
    private static final int AETHER = 3;
    private final Mate a;
    private final Mate b;
    private final Mate c;

    GiftPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        c = mates.get(2);
        if (Boolean.getBoolean("accept.again")) {
            again();
            return;
        }
        if (Boolean.getBoolean("accept.lan")) {
            then(this::been);
        }
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(this::floor);
        comes(a, "the first guest");
        comes(b, "a second guest");
        then(() -> told(a, "the first guest, with the second there", 1));
        then(a::leave);
        until(200, a::gone, () -> fail("gifts: the host never let the guest go"));
        then(() -> a.ask("join"));
        until(2400, a::arrived, () -> fail("gifts: " + a.name + " did not come back"));
        stays(a, 400);
        then(() -> told(a, "the first guest, 400 ticks after it came back", 1));
    }

    private void again() {
        then(() -> a.ask("join"));
        until(2400, a::arrived, () -> fail("gifts: " + a.name + " did not come back"));
        stays(a, 100);
        then(() -> told(a, "the host started again, the first guest", 1));
        then(() -> {
            java.util.Arrays.fill(a.player().inventory.items, null); // used up: none comes again
            been();
        });
        stays(a, 100);
        then(() -> told(a, "the first guest, with both used up", 0));
        then(this::floor);
        join(c, 3.5, -1.5);
        then(this::floor);
        comes(c, "a guest where the host's player was there before it");
    }

    private void been() {
        net.minecraft.stat.achievement.AchievementStat aether = (net.minecraft.stat.achievement.AchievementStat) constant(
                "AetherAchievements", "enterAether");
        host.mc.stats.increment(aether, 1);
        System.out.println("PLAY note the game of the host's own player" + (host.mc.player == null ? "" : ", "
                + host.mc.player.name + " in its world,") + " has been in the Aether: " + host.mc.stats.hasAchievement(aether));
    }

    private void comes(Mate mate, String who) {
        then(() -> {
            java.util.Arrays.fill(mate.player().inventory.items, null);
            told(mate, who + ", before", 0);
            host.as(mate.player(), () -> {
                try {
                    Class.forName("DimensionBase").getMethod("usePortal", int.class).invoke(null, AETHER);
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            });
        });
        stays(mate, 1);
        then(() -> System.out.println("PLAY note gifts: " + who + " after 1 tick has " + has(mate)));
        stays(mate, 39);
        then(() -> told(mate, who + ", after 40 ticks", 1));
        stays(mate, 360);
        then(() -> told(mate, who + ", after 400 ticks", 1));
    }

    /** It stands there on a place made level. */
    private void stays(Mate mate, int ticks) {
        for (int i = 0; i < ticks; i++) {
            then(() -> {
                GuestPlayer p = mate.player();
                p.health = 20;
                p.fallDistance = 0.0F;
                JourneyPlay.level(p);
                new HostedGame(host, mate).stand(mate == a ? 0.5 : 3.5, Y, -1.5, 0.0F, 30.0F);
            });
            rest(1);
        }
    }

    private static Object constant(String type, String field) {
        try {
            return Class.forName(type).getField(field).get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static String has(Mate mate) {
        return of(mate, "LoreBook") + " books of lore and " + of(mate, "CloudParachute") + " parachutes";
    }

    private static int of(Mate mate, String item) {
        int id = ((Item) constant("AetherItems", item)).id;
        int out = 0;
        for (ItemStack stack : mate.player().inventory.items) {
            out += stack != null && stack.id == id ? stack.size : 0;
        }
        return out;
    }

    private void told(Mate mate, String who, int each) {
        String other = seesOther(mate);
        String what = "gifts: " + who + " in dimension " + mate.player().dimension + " has " + has(mate) + (other == null ? ""
                : ", but its client shows another " + other);
        if (of(mate, "LoreBook") == each && of(mate, "CloudParachute") == each && other == null) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
