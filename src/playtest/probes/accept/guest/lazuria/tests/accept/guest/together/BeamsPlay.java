package lazuria.tests.accept.guest.together;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;

/**
 * BuildCraft's beams as two guests see them ({@code guests125 --play=beams}): between path markers, about landmarks, along
 * the path a builder follows, and the laser that feeds an assembly table. One guest sets it all up, the other comes in
 * once the beams are there. A mod never names such an entity to the game, so its save data is empty: a guest's had no ends
 * and no texture, and drawing it ended that guest's game.
 */
final class BeamsPlay extends Script {
    private static final int UP = 1;
    private static final int EAST = 5;
    /** A guest hears of a change at the entity's interval, 3 ticks: its state is one of the host's last few. */
    private static final int LATE = 6;
    private final Mate a;
    private final Mate b;
    private boolean lit;
    private boolean fed;
    private final Deque<TreeMap<Integer, String>> lately = new ArrayDeque<>();

    BeamsPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        rest(20);
        use("BlockPathMarker", 0, -6, Y - 1, -6, UP);
        use("BlockPathMarker", 0, -6, Y - 1, -2, UP);
        touch(-6, Y, -6);
        rest(40);
        use("BlockBuilder", 0, -6, Y - 1, -1, UP); // it takes the markers up, and shows the path itself
        use("BlockPathMarker", 0, 1, Y - 1, 6, UP);
        use("BlockPathMarker", 0, 6, Y - 1, 6, UP);
        touch(1, Y, 6);
        use("BlockMarker", 0, -6, Y - 1, 3, UP);
        use("BlockMarker", 0, -3, Y - 1, 3, UP);
        use("BlockMarker", 0, -6, Y - 1, 6, UP);
        touch(-6, Y, 3);
        rest(40);
        laser();
        until(3000, () -> lately.getLast().values().stream().anyMatch(state -> state.startsWith("EntityEnergyLaser ")),
                () -> fail("the laser never lit the table"));
        rest(100);
        then(() -> {
            String all = lately.getLast().values().toString();
            int paths = all.split("EntityLaser ", -1).length - 1;
            if (paths < 2 || !all.contains("EntityBlock ") || !all.contains("EntityEnergyLaser ")) {
                fail("not every kind of beam is there: " + all);
            }
        });
        look(a, "who set them up");
        join(b, 5.5, 2.5);
        rest(20);
        look(b, "who came in once they were there");
        rest(100);
        look(a, "100 ticks on");
        look(b, "100 ticks on");
        then(() -> world.setBlock(1, Y, 6, 0, 0));
        then(() -> world.setBlock(4, Y, -5, 0, 0));
        rest(20);
        look(a, "with a path marker and the table gone");
        look(b, "with a path marker and the table gone");
    }

    /** A table a guest gave a recipe asks for a laser's light. An engine would feed it in bursts until it is hot. */
    private void laser() {
        then(() -> world.setBlock(0, Y, -5, 1, 0));
        use("BlockLaser", 0, 0, Y, -5, EAST);
        then(() -> world.setBlock(0, Y, -5, 0, 0));
        use("BlockAssemblyTable", 0, 4, Y - 1, -5, UP);
        then(() -> {
            put(4, 0, 351, 32, 1);
            put(4, 1, 331, 64, 0);
            put(4, 2, 265, 64, 0);
        });
        touch(4, Y, -5);
        rest(6);
        then(() -> a.act("mouse 55 -59 0"));
        rest(10);
        then(() -> a.act("close"));
        then(() -> fed = true);
    }

    private void put(int x, int slot, int id, int count, int meta) {
        ((net.minecraft.inventory.Inventory) host.world.getBlockEntity(x, Y, -5)).setItem(slot,
                new net.minecraft.item.ItemStack(id, count, meta));
    }

    private void use(String block, int meta, int x, int y, int z, int side) {
        then(() -> {
            int[] stack = {number(block), meta, 1};
            stand(a, x + 0.5, z - 1.5);
            a.act("select 0");
            a.act("hold " + HostedGame.text(stack));
            a.player().inventory.items[0] = HostedGame.stack(stack);
            a.act("use " + x + " " + y + " " + z + " " + side);
        });
        rest(4);
    }

    /** With an empty hand. */
    private void touch(int x, int y, int z) {
        then(() -> {
            stand(a, x + 0.5, z - 1.5);
            a.player().inventory.items[0] = null;
            a.act("hold -");
            a.act("use " + x + " " + y + " " + z + " 1");
        });
        rest(4);
    }

    private static int number(String type) {
        for (Block block : Block.BY_ID) {
            if (block != null && block.getClass().getName().contains("buildcraft.")
                    && block.getClass().getSimpleName().equals(type)) {
                return block.id;
            }
        }
        throw new IllegalStateException("BuildCraft has no " + type);
    }

    private void feed() {
        Object laser = host.world.getBlockEntity(1, Y, -5);
        try {
            Object power = laser.getClass().getMethod("getPowerProvider").invoke(laser);
            power.getClass().getField("energyStored").setFloat(power, 100.0F);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private String stacks(int x) {
        Object at = host.world.getBlockEntity(x, Y, -5);
        StringBuilder out = new StringBuilder();
        for (int i = 0; at instanceof net.minecraft.inventory.Inventory && i < ((net.minecraft.inventory.Inventory) at).getSize(); i++) {
            out.append(HostedGame.text(HostedGame.triple(((net.minecraft.inventory.Inventory) at).getItem(i)))).append(' ');
        }
        return out.toString();
    }

    @Override
    void everyTick() {
        if (fed) {
            feed();
        }
        TreeMap<Integer, String> now = Beams.byNumber(host.world);
        boolean light = now.values().stream().anyMatch(state -> state.startsWith("EntityEnergyLaser "));
        if (light != lit) {
            lit = light;
            System.out.println("PLAY note the laser is " + (lit ? "lit" : "out") + " at tick " + host.ticks + ", the table holds "
                    + stacks(4));
        }
        lately.addLast(now);
        if (lately.size() > LATE) {
            lately.removeFirst();
        }
    }

    private void look(Mate mate, String when) {
        then(() -> {
            Map<Integer, String> now = lately.getLast();
            Map<String, Integer> kinds = new TreeMap<>();
            now.values().forEach(state -> kinds.merge(state.split(" ")[0], 1, Integer::sum));
            Map<Integer, String> shown = new TreeMap<>();
            for (String line : mate.act("beams").split("\n")) {
                String[] f = line.split(" ", 2);
                if (f.length > 1) {
                    shown.put(Integer.parseInt(f[0]), f[1]);
                }
            }
            String who = mate.name + ", " + when + ": ";
            int wrong = shown.size() == now.size() ? 0 : 1;
            for (Map.Entry<Integer, String> each : now.entrySet()) {
                String seen = shown.get(each.getKey());
                if (lately.stream().noneMatch(tick -> java.util.Objects.equals(tick.get(each.getKey()), seen))) {
                    wrong++;
                    System.out.println("PLAY note " + who + each.getValue() + " is seen as " + seen);
                }
            }
            String drawn = mate.act("draw-beams");
            if (wrong == 0 && drawn.equals("drawn") && !now.isEmpty()) {
                ok(who + kinds + ", each as the host has it");
            } else {
                fail(who + kinds + ", sees " + shown.size() + ", " + wrong + " otherwise; " + drawn);
            }
        });
    }
}
