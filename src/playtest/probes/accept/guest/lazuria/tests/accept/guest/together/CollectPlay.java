package lazuria.tests.accept.guest.together;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;

/**
 * The machines of the loaded mods that take what lies on the ground (collectors, hoppers, conveyors), each with a pile
 * dropped on it and one beside it: at every moment both guests see as many lie there as the host has.
 */
final class CollectPlay extends Script {
    /** A guest hears of the host's tick in one of the next. */
    private static final int LATE = 4;
    private static final String TAKES = "(?i).*(collector|hopper|conveyor|vacuum).*";
    private final Deque<String> lately = new ArrayDeque<>();

    CollectPlay(Host host, List<Mate> mates) {
        super(host, mates);
        then(this::floor);
        join(mates.get(0), 0.5, -5.5);
        join(mates.get(1), 3.5, -5.5);
        rest(70);
        int found = 0;
        for (int id = 1; id < Block.BY_ID.length; id++) {
            Block block = Block.BY_ID[id];
            String name = block == null ? "" : block.getClass().getSimpleName() + " " + block.getTranslationKey();
            if (name.matches(TAKES)) {
                machine(id, 0, name);
                found++;
            } else if (name.startsWith("BlockFactory")) { // MineFactory's machines are one block's kinds
                several(id, name);
            }
        }
        int machines = found;
        then(() -> System.out.println("PLAY note " + machines + " kinds of block take things from the ground"));
    }

    private void several(int id, String name) {
        then(() -> {
            for (int meta = 0; meta < 16; meta++) {
                world.setBlock(0, Y, 0, 0, 0);
                world.setBlock(0, Y, 0, id, meta);
                Object entity = host.world.getBlockEntity(0, Y, 0);
                String kind = entity == null ? "none" : entity.getClass().getSimpleName();
                System.out.println("PLAY note " + id + ":" + meta + " " + name + " is " + kind);
                if (kind.matches(TAKES)) {
                    machine(id, meta, kind);
                }
            }
        });
    }

    private void machine(int id, int meta, String name) {
        then(() -> {
            for (Object o : host.world.entities.toArray()) {
                if (o instanceof ItemEntity) {
                    ((Entity) o).remove();
                }
            }
            floor();
            world.setBlock(0, Y, 0, id, meta);
            world.setBlock(1, Y, 0, 54, 0);
            stand(mates.get(0), 0.5, -5.5);
            stand(mates.get(1), 3.5, -5.5);
        });
        rest(20);
        int[] wrong = {0, 0};
        String[] first = {""};
        String[] start = {""};
        then(() -> {
            lately.clear();
            world.drop(0.5, Y + 1.3, 0.5, new int[] {4, 0, 6});
            world.drop(0.5, Y + 0.3, 1.5, new int[] {3, 0, 4});
            start[0] = Sights.drops(host.world, 0.5, Y, 0.5);
        });
        rest(LATE);
        int[] left = {300};
        until(300, () -> {
            lately.add(Sights.drops(host.world, 0.5, Y, 0.5));
            if (lately.size() > LATE) {
                lately.poll();
            }
            for (int i = 0; i < 2; i++) {
                String seen = mates.get(i).act("drops");
                if (left[0] < 300 - LATE && !lately.contains(seen)) {
                    first[0] = wrong[0] + wrong[1] == 0 ? seen + " for " + lately.peekLast() + " with " + left[0] + " ticks left" : first[0];
                    wrong[i]++;
                }
            }
            return left[0]-- <= 0;
        }, () -> { });
        then(() -> {
            String end = Sights.drops(host.world, 0.5, Y, 0.5);
            String what = name + " (" + id + "): of " + start[0] + " the host has " + end + ", the guests " + mates.get(0).act("drops")
                    + " and " + mates.get(1).act("drops");
            if (wrong[0] + wrong[1] == 0) {
                ok(what);
            } else {
                fail(what + "; " + wrong[0] + " and " + wrong[1] + " ticks it was another, first " + first[0]);
            }
        });
    }
}
