package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * A guest lays eight stones in the grid of each bench of the pack and closes it, or leaves the game with it open: eight
 * stones fall, not sixteen and not none.
 */
final class BenchPlay extends Script {
    private static final String STONE = "4:0";
    private static final String[] BENCHES = {"CraftingTableBlock", "BlockWorkbench", "BlockNetherCrafter", "FCBlockAnvil"};
    private final Mate a;
    private int played;

    BenchPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 9.5, 9.5);
        then(this::floor);
        rest(70);
        for (int id = 1; id < Block.BY_ID.length; id++) {
            String type = Block.BY_ID[id] == null ? "" : Block.BY_ID[id].getClass().getSimpleName();
            if (id == 58 || java.util.Arrays.asList(BENCHES).contains(type)) {
                int bench = id;
                then(() -> bench(bench, false));
                then(() -> bench(bench, true));
            }
        }
        then(() -> {
            if (played < 3) {
                fail("bench: only " + played + " benches took stones");
            }
        });
    }

    private void bench(int id, boolean leaves) {
        String what = "bench: " + Block.BY_ID[id].getClass().getName() + (leaves ? ", its guest leaves" : ", closed");
        HostedGame game = new HostedGame(host, a);
        floor();
        world.setBlock(0, Y, 0, id, 0);
        stand(a, 0.5, -1.5);
        for (Object each : new java.util.ArrayList<>((List<?>) host.world.entities)) { // the stones of the bench before
            if (each instanceof net.minecraft.entity.ItemEntity) {
                ((net.minecraft.entity.ItemEntity) each).remove();
            }
        }
        rest(3);
        then(() -> lay(id, leaves, what, game));
    }

    private void lay(int id, boolean leaves, String what, HostedGame game) {
        for (int slot = 0; slot < 36; slot++) {
            game.give(slot, null);
        }
        game.give(9, new int[] {4, 0, 8});
        a.act("select 8");
        a.act("use 0 " + Y + " 0 1");
        a.act("declare");
        rest(6);
        then(() -> {
            String[] slots = a.act("slots").split(" ");
            int bag = java.util.Arrays.asList(slots).indexOf(STONE + "*8");
            if (a.act("menu").equals("none") || bag < 0) {
                fail(what + ": it opens no menu with the stones: " + a.act("menu"));
                return;
            }
            long before = count().getOrDefault(STONE, 0L);
            a.act("click " + bag + " 0 false");
            a.act("click 1 0 false");
            rest(3);
            then(() -> {
                if (!a.act("slots").split(" ")[1].equals(STONE + "*8")) {
                    fail(what + ": the grid took no stones: " + a.act("slots"));
                    return;
                }
                played++;
                if (leaves) {
                    a.leave();
                    until(200, a::gone, () -> fail(what + ": the host never let the guest go"));
                } else {
                    a.act("close");
                }
                rest(5);
                then(() -> {
                    long now = count().getOrDefault(STONE, 0L);
                    if (now == before) {
                        ok(what + ": " + now + " stones, as before");
                    } else {
                        fail(what + ": " + before + " stones before, " + now + " after");
                    }
                });
                if (leaves) {
                    join(a, 0.5, -1.5);
                    rest(70);
                }
            });
        });
    }
}
