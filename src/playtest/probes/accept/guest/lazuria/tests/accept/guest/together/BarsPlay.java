package lazuria.tests.accept.guest.together;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;

/**
 * The bars of IC2's electric machines as a guest opens them ({@code MovedFields.numbers}): full, run dry since the guest
 * looked last, and full again. IC2 tells the screen its bar in a message of its own as it opens, and our word of the
 * machine's numbers, which comes behind it, must not put it back.
 */
final class BarsPlay extends Script {
    private static final String BLOCK = "ic2.common.BlockMachine";
    private static final String BAR = "getChargeLevel";
    private final Mate a;
    private int machines;

    BarsPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(mates.get(1), 4.5, 6.5);
        then(this::floor);
        rest(70);
        for (int id = 1; id < Block.BY_ID.length; id++) {
            if (Block.BY_ID[id] != null && Block.BY_ID[id].getClass().getName().endsWith(BLOCK)) {
                for (int kind = 0; kind < 16; kind++) {
                    int block = id;
                    int each = kind;
                    then(() -> machine(block, each));
                }
            }
        }
        then(() -> {
            if (machines == 0) {
                fail("bars: this pack has no electric machine of IC2's");
            }
        });
    }

    private void machine(int id, int kind) {
        a.act("close");
        stand(a, 0.5, -1.5);
        world.setBlock(0, Y, 0, 0, 0);
        world.setBlock(0, Y, 0, id, kind);
        rest(3);
        then(() -> {
            BlockEntity machine = host.world.getBlockEntity(0, Y, 0);
            if (machine == null || !Gauges.of(machine).containsKey(BAR) || field(machine, "energy") == null) {
                return;
            }
            machines++;
            String name = machine.getClass().getSimpleName();
            energy(machine, true);
            opened(name + ", full", machine, 1.0);
            then(() -> energy(machine, false));
            opened(name + ", run dry since", machine, 0.0);
            then(() -> energy(machine, true));
            opened(name + ", full again", machine, 1.0);
        });
    }

    private void opened(String what, BlockEntity machine, double bar) {
        rest(20);
        then(() -> {
            a.act("select 8");
            a.act("hold -");
            a.act("use 0 " + Y + " 0 1");
        });
        rest(15);
        then(() -> {
            String screen = a.act("screen");
            Map<String, String> guest = new TreeMap<>();
            for (String gauge : a.act("gauges 0 " + Y + " 0").split(" ")) {
                guest.put(gauge.split("=")[0], gauge.substring(gauge.indexOf('=') + 1));
            }
            String stored = SettingsPlay.read(a.act("fields 0 " + Y + " 0")).get("energy");
            String line = "bars: " + what + ": the host's bar " + Gauges.of(machine).get(BAR) + " of " + value(machine) + ", the guest's "
                    + guest.get(BAR) + " of " + stored + " in " + screen;
            if (!screen.isEmpty() && Double.compare(Gauges.of(machine).get(BAR), bar) == 0 && (bar + "").equals(guest.get(BAR))
                    && stored.equals("" + value(machine))) {
                ok(line);
            } else {
                fail(line);
            }
            a.act("close");
        });
    }

    private static void energy(BlockEntity machine, boolean full) {
        try {
            field(machine, "energy").setInt(machine, full ? field(machine, "maxEnergy").getInt(machine) : 0);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static int value(BlockEntity machine) {
        try {
            return field(machine, "energy").getInt(machine);
        } catch (IllegalAccessException error) {
            throw new IllegalStateException(error);
        }
    }

    private static Field field(BlockEntity machine, String name) {
        for (Class<?> type = machine.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals(name) && field.getType() == int.class) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        return null;
    }
}
