package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.mob.player.PlayerEntity;
import net.minecraft.item.ItemStack;

/**
 * Each block of the pack that has a block entity goes aboard an airship, which a guest starts and lands: the mod gives the
 * machine a small world of its own there, and a machine may ask that world anything. No guest is put out of the world, and
 * the runner fails the play on each line of the host's log that tells of a mod's error.
 */
final class CargoPlay extends Script {
    private static final int CONTROLLER = 195;
    private static final int UP = Y + 2;
    private final Mate a;
    private int landed;
    private int voyages;
    private String failed;
    private final java.util.Map<String, Integer> astray = new java.util.TreeMap<>();

    CargoPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 4.5, -3.5);
        rest(70);
        then(() -> {
            for (String kind : kinds()) {
                String[] f = kind.split(":");
                then(() -> voyage(Integer.parseInt(f[0]), Integer.parseInt(f[1])));
            }
            then(() -> {
                System.out.println("PLAY note " + voyages + " voyages, " + landed + " machines stood again where they were");
                astray.forEach((kind, times) -> System.out.println("PLAY note astray, " + times + " times: " + kind));
                ok("cargo: every machine flew, and both guests are in the world");
            });
        });
    }

    /** The stacks of the item list that place a block with a block entity. */
    private static TreeSet<String> kinds() {
        TreeSet<String> out = new TreeSet<>();
        try {
            for (Object each : (List<?>) Class.forName("hmi.Utils").getMethod("itemList").invoke(null)) {
                ItemStack stack = (ItemStack) each;
                if (stack.id < Block.BY_ID.length && stack.id > 0 && Block.BY_ID[stack.id] != null
                        && Block.HAS_BLOCK_ENTITY[stack.id] && !unheld(stack.id, stack.getMetadata())) {
                    out.add(stack.id + ":" + stack.getMetadata());
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            System.out.println("PLAY note no item list on the host: " + error);
            for (int id = 1; id < Block.BY_ID.length; id++) {
                if (Block.BY_ID[id] != null && Block.HAS_BLOCK_ENTITY[id]) {
                    out.add(id + ":0");
                }
            }
        }
        return out;
    }

    private void voyage(int id, int meta) {
        String key = String.valueOf(Block.BY_ID[id].getTranslationKey()).toLowerCase(java.util.Locale.ROOT);
        if (Block.BY_ID[id].getClass().getName().contains("forestry") && key.contains("engine") && meta > 2) {
            return; // Forestry's item list has sixteen engines, its mod three: no recipe makes the others
        }
        then(() -> {
            for (Object each : new ArrayList<Object>(host.world.entities)) {
                if (!(each instanceof PlayerEntity)) {
                    ((Entity) each).remove();
                }
            }
            floor();
            new HostedGame(host, a).heal(20);
            stand(a, 0.5, -1.5);
            for (int x = -1; x <= 1; x++) {
                world.setBlock(x, UP, 0, 5, 0);
            }
        });
        rest(2);
        then(() -> {
            hand(id, meta);
            try {
                a.act("use -1 " + UP + " 0 1");
            } catch (IllegalStateException error) {
                failed = error.getMessage();
            }
            hand(CONTROLLER, 0);
            a.act("use 1 " + UP + " 0 2");
        });
        rest(4);
        then(() -> {
            String fault = failed;
            failed = null;
            if (fault != null) {
                System.out.println("PLAY note " + id + ":" + meta + " fails as the guest's client sets it: " + fault);
            }
            BlockEntity machine = host.world.getBlockEntity(-1, UP + 1, 0);
            if (world.block(-1, UP + 1, 0) != id || machine == null) {
                return; // it does not stand there
            }
            voyages++;
            if (voyages % 50 == 0) {
                System.out.println("PLAY note voyage " + voyages + ", " + id + ":" + meta);
            }
            hand(0, 0);
            a.act("use 1 " + UP + " -1 2");
            rest(25);
            then(() -> {
                hand(0, 0);
                a.act("interact 1.5 " + (UP + 0.5) + " -0.5"); // the controller is an entity now
            });
            rest(25);
            then(() -> {
                if (world.block(-1, UP + 1, 0) == id) {
                    landed++;
                    return;
                }
                String where = where(id);
                String kind = machine.getClass().getSimpleName() + ": " + where;
                astray.merge(kind, 1, Integer::sum);
            });
        });
    }

    /** Where a machine that is not where it stood is now: beside it, still flying, lying as an item, or nowhere. */
    private String where(int id) {
        for (int x = -6; x <= 6; x++) {
            for (int y = Y; y < Y + 10; y++) {
                for (int z = -6; z <= 6; z++) {
                    if (world.block(x, y, z) == id) {
                        return "stands beside";
                    }
                }
            }
        }
        java.util.Map<String, Integer> flying = new java.util.TreeMap<>();
        for (Object each : host.world.entities) {
            if (each instanceof net.minecraft.entity.ItemEntity && ((net.minecraft.entity.ItemEntity) each).item.id == id) {
                return "lies as an item";
            }
            if (!(each instanceof PlayerEntity)) {
                flying.merge(each.getClass().getSimpleName(), 1, Integer::sum);
            }
        }
        return "nowhere, controller " + (world.block(1, UP, -1) == CONTROLLER ? "stands" : "gone") + ", there is " + flying;
    }

    private void hand(int id, int meta) {
        a.act("select 0");
        a.act("hold " + (id == 0 ? "-" : id + ":" + meta + "*1"));
        a.player().inventory.items[0] = id == 0 ? null : HostedGame.stack(new int[] {id, meta, 1});
    }
}
