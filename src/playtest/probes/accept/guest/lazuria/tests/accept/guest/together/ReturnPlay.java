package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;

/**
 * What lies about a guest whose chunks leave and come back within a tick ({@code guests125 --play=return}), as when a mod
 * moves it off and back: the host never stops showing it those items, so the guest's own client has to put them back as
 * their chunk returns. Before, the guest was away for a while, and the host took what it saw there: such ones must not
 * hold the others up.
 */
final class ReturnPlay extends Script {
    private static final int ROUNDS = 5;
    private static final int AWAY = 400;
    private final Mate a;

    ReturnPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(mates.get(1), 7.5, 7.5);
        join(a, 0.5, -1.5);
        then(() -> {
            for (int i = 0; i < 12; i++) {
                lay(-6 + i, 5.5);
            }
        });
        rest(40);
        look("at first");
        pile();
        for (int i = 0; i < 3; i++) {
            numbers();
        }
        for (int round = 1; round <= ROUNDS; round++) {
            for (int i = 0; i < 60; i++) { // held up: there is no floor, and a dead guest is sent no land
                then(() -> stand(a, AWAY, AWAY));
                rest(1);
            }
            then(() -> stand(a, 0.5, -1.5));
            rest(60);
            look("after a while away");
            then(() -> {
                stand(a, AWAY, AWAY);
                stand(a, 0.5, -1.5);
            });
            rest(60);
            look("after a tick away");
        }
        for (int round = 1; round <= 4 * ROUNDS; round++) {
            then(() -> {
                stand(a, AWAY, AWAY);
                stand(a, 0.5, -1.5);
            });
            rest(30);
            look("a tick away again");
        }
    }

    /** A machine draws from a pile: the host's makes it smaller for the guest, the guest's own copy of it does not. */
    private void pile() {
        ItemEntity[] pile = new ItemEntity[1];
        then(() -> {
            pile[0] = lay(2.5, 3.5);
            pile[0].item.size = 6;
        });
        rest(10);
        then(() -> {
            lies(pile[0], 6, "at first");
            pile[0].item.size = 3;
        });
        rest(10);
        then(() -> {
            lies(pile[0], 3, "after the host's machine took three");
            a.act("pile " + pile[0].networkId + " 1");
        });
        rest(10);
        then(() -> {
            lies(pile[0], 3, "after its own machine took two");
            a.act("pile " + pile[0].networkId + " 0");
        });
        rest(10);
        then(() -> {
            lies(pile[0], 3, "after its own machine took all");
            pile[0].remove();
        });
        rest(10);
        then(() -> {
            String seen = a.act("pile " + pile[0].networkId);
            if (seen.equals("none")) {
                ok("return, a pile the host took away is gone");
            } else {
                fail("return, a pile the host took away: the guest sees " + seen);
            }
        });
    }

    private void lies(ItemEntity pile, int count, String when) {
        String what = "return, a pile " + when + ": the host has " + pile.item.size + ", the guest " + a.act("pile " + pile.networkId);
        if (what.endsWith("has " + count + ", the guest " + count)) {
            ok(what);
        } else {
            fail(what);
        }
    }

    /**
     * New ones come while this client's own count runs among the numbers of those that lie there, as it does once mods
     * have made some thousand entities on the guest: each has a number of that count until its packet has given it its own.
     */
    private void numbers() {
        then(() -> {
            int first = Integer.MAX_VALUE;
            for (Object each : host.world.entities) {
                if (each instanceof ItemEntity && near((ItemEntity) each)) {
                    first = Math.min(first, ((ItemEntity) each).networkId);
                }
            }
            a.act("count-from " + first);
            for (int i = 0; i < 12; i++) {
                lay(-6 + i, 6.5);
            }
        });
        rest(40);
        look("with new ones numbered as they are");
        then(() -> {
            for (Object each : new java.util.ArrayList<Object>(host.world.entities)) {
                if (each instanceof ItemEntity && (int) Math.floor(((ItemEntity) each).z) == 6) {
                    ((ItemEntity) each).remove();
                }
            }
        });
        rest(20);
        look("with those gone again");
    }

    private ItemEntity lay(double x, double z) {
        ItemEntity item = new ItemEntity(host.world, x, Y + 0.5, z, new ItemStack(4, 1, 0));
        item.velocityX = 0;
        item.velocityZ = 0;
        item.pickUpDelay = 100_000;
        host.world.addEntity(item);
        return item;
    }

    private static boolean near(ItemEntity item) {
        return near("@" + (int) Math.floor(item.x) + "," + (int) Math.floor(item.z));
    }

    private void look(String when) {
        then(() -> {
            long there = host.world.entities.stream().filter(e -> e instanceof ItemEntity && near((ItemEntity) e)).count();
            // of its items alone: a creature that walks over the line made thirteen of twelve
            long seen = java.util.Arrays.stream(a.act("items").split("; ")).filter(e -> e.contains("@")).filter(e -> {
                String[] at = e.substring(e.indexOf('@') + 1, e.indexOf(" age ")).split(",");
                return near("@" + (int) Math.floor(Double.parseDouble(at[0])) + "," + (int) Math.floor(Double.parseDouble(at[2])));
            }).count();
            if (a.player().health < 20) {
                fail("return, " + when + ": " + a.name + " is hurt");
            }
            String what = "return, " + when + ": " + there + " items lie there, the guest sees " + seen;
            if (seen == there) {
                ok(what);
            } else {
                fail(what + "; the host has " + host.world.entities.stream().filter(e -> e instanceof ItemEntity
                        && near((ItemEntity) e)).map(e -> String.valueOf(((ItemEntity) e).networkId))
                        .collect(java.util.stream.Collectors.joining(" ")) + ", the guest " + a.act("items"));
            }
        });
    }

    /** An entity the guest told of, on the line the first items lie on. */
    private static boolean near(String entity) {
        String[] at = entity.substring(entity.indexOf('@') + 1).split(",");
        return Integer.parseInt(at[1]) == 5 && Math.abs(Integer.parseInt(at[0])) < 8;
    }
}
