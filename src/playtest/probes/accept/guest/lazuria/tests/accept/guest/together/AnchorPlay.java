package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import lazuria.tests.accept.guest.PackPlay;
import net.minecraft.block.entity.FurnaceBlockEntity;
import net.minecraft.item.ItemStack;

/**
 * Railcraft's world anchor on a dedicated host: a guest places it beside a furnace far from the start, and a furnace
 * alone farther on, then goes home. The first furnace goes on smelting with nobody near; the second's chunk unloads, and
 * the first's too once the anchor is gone.
 */
final class AnchorPlay extends Script {
    private static final int ANCHOR = 209;
    private static final int FURNACE = 62;
    private static final int KEPT = 600;
    private static final int ALONE = 900;
    private static final int AWAY = 700;
    private final Mate a;

    AnchorPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 0.5, 4.5);
        then(this::floor);
        there(KEPT);
        then(() -> {
            int anchor = PackPlay.now(ANCHOR);
            int[] item = {anchor, 0, 1};
            furnace(KEPT);
            a.act("select 0");
            a.act("hold " + HostedGame.text(item));
            a.player().inventory.items[0] = HostedGame.stack(item);
            a.act("use " + KEPT + " " + (Y - 1) + " 0 1");
            check("the guest places the anchor", world.block(KEPT, Y, 0) == anchor);
        });
        rest(40);
        there(ALONE);
        then(() -> furnace(ALONE));
        rest(40);
        then(() -> stand(a, 0.5, -1.5));
        for (int i = 0; i < AWAY / 100; i++) {
            rest(100);
            then(() -> System.out.println("PLAY note away: the anchor's chunk is " + (loaded(KEPT) ? "loaded" : "gone")
                    + ", the other " + (loaded(ALONE) ? "loaded" : "gone")));
        }
        then(() -> {
            check("with nobody near, the anchor's chunk stays", loaded(KEPT));
            check("the one without an anchor goes", !loaded(ALONE));
            int made = loaded(KEPT) ? made(KEPT) : -1;
            check("the furnace by the anchor went on: " + made + " smelted", made >= 3);
        });
        there(KEPT);
        rest(20);
        then(() -> {
            int made = made(KEPT);
            world.setBlock(KEPT, Y, 0, 0, 0);
            System.out.println("PLAY note back at the anchor: " + made + " smelted; it is taken away");
        });
        rest(20);
        then(() -> stand(a, 0.5, -1.5));
        rest(300);
        then(() -> check("once the anchor is gone, its chunk goes too", !loaded(KEPT)));
    }

    /** The guest stands beside the place, on a floor of its own. */
    private void there(int x) {
        then(() -> stand(a, x + 0.5, -1.5));
        until(600, () -> {
            stand(a, x + 0.5, -1.5);
            for (int dx = -3; loaded(x) && dx <= 3; dx++) {
                for (int z = -3; z <= 3; z++) {
                    world.setBlock(x + dx, Y - 1, z, 1, 0);
                }
            }
            return a.act("loaded " + x + " " + (Y - 1) + " 0").equals("true");
        }, () -> fail("the guest never got the chunk at " + x));
        rest(5);
    }

    private void furnace(int x) {
        world.setBlock(x + 1, Y, 0, FURNACE, 2);
        FurnaceBlockEntity furnace = (FurnaceBlockEntity) host.world.getBlockEntity(x + 1, Y, 0);
        furnace.setItem(0, new ItemStack(15, 32, 0));
        furnace.setItem(1, new ItemStack(263, 16, 0));
    }

    private int made(int x) {
        Object furnace = host.world.getBlockEntity(x + 1, Y, 0);
        ItemStack out = furnace instanceof FurnaceBlockEntity ? ((FurnaceBlockEntity) furnace).getItem(2) : null;
        return out == null ? 0 : out.size;
    }

    private boolean loaded(int x) {
        return host.world.getChunkSource().hasChunk(x >> 4, 0);
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("anchor: " + what);
        } else {
            fail("anchor: " + what);
        }
    }
}
