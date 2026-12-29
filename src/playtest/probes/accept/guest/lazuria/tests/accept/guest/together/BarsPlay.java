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
 * machine's numbers, which comes behind it, must not put it back. And the bar of Railcraft's coke oven at work, whose total
 * time is told once and is not in the save data that a guest builds the oven anew from.
 */
final class BarsPlay extends Script {
    private static final String BLOCK = "ic2.common.BlockMachine";
    private static final String BAR = "getChargeLevel";
    private static final String OVEN_BLOCK = "railcraft.common.utility.BlockUtility";
    private static final int OVEN = 7;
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
        then(this::oven);
        then(() -> {
            if (machines == 0) {
                fail("bars: this pack has no electric machine of IC2's");
            }
        });
    }

    private void machine(int id, int kind) {
        a.act("close");
        stand(a, 0.5, -1.5);
        air(0, Y, 0);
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

    /** Three by three by three about an empty middle, as Railcraft's case for it sets one. */
    private void oven() {
        a.act("close");
        int id = 1;
        while (id < Block.BY_ID.length && (Block.BY_ID[id] == null || !Block.BY_ID[id].getClass().getName().endsWith(OVEN_BLOCK))) {
            id++;
        }
        if (id == Block.BY_ID.length) {
            fail("bars: this pack has no coke oven");
            return;
        }
        for (int at = 0; at < 27; at++) {
            world.setBlock(at % 3, Y + at / 9, 1 + at / 3 % 3, at == 13 ? 0 : id, at == 13 ? 0 : OVEN);
        }
        stand(a, 1.5, -1.5);
        rest(60);
        then(() -> {
            BlockEntity oven = null;
            for (Object each : host.world.blockEntities) {
                BlockEntity one = (BlockEntity) each;
                boolean here = one.x >= 0 && one.x < 3 && one.y >= Y && one.y < Y + 3 && one.z > 0 && one.z < 4;
                oven = here && "true".equals(SettingsPlay.read(SettingsPlay.fields(one)).get("master")) ? one : oven;
            }
            if (oven == null) {
                fail("bars: no coke oven came of its bricks");
                return;
            }
            BlockEntity at = oven;
            ((net.minecraft.inventory.Inventory) at).setItem(0, new net.minecraft.item.ItemStack(net.minecraft.item.Item.COAL, 8));
            until(200, () -> !"3600".equals(SettingsPlay.read(SettingsPlay.fields(at)).get("cookTimeTotal")),
                    () -> fail("bars: the oven's time stays the one every oven starts with"));
            for (int look = 1; look <= 4; look++) {
                int each = look;
                rest(97); // its save data changes with its work, and the guest builds it anew
                then(() -> told(at, each));
            }
        });
    }

    private void told(BlockEntity oven, int look) {
        Map<String, String> guest = new TreeMap<>();
        for (String gauge : a.act("gauges " + oven.x + " " + oven.y + " " + oven.z).split(" ")) {
            guest.put(gauge.split("=")[0], gauge.substring(gauge.indexOf('=') + 1));
        }
        Map<String, Double> own = Gauges.of(oven);
        String line = "bars: a coke oven at work, look " + look + ": the host's bar " + own.get("getCookProgressScaled") + " of "
                + own.get("getTotalCookTime") + ", the guest's " + guest.get("getCookProgressScaled") + " of " + guest.get("getTotalCookTime");
        if (("" + own.get("getTotalCookTime")).equals(guest.get("getTotalCookTime")) && own.get("getCookTime") > 0
                && Math.abs(own.get("getCookProgressScaled") - Double.parseDouble(guest.get("getCookProgressScaled"))) <= 1.0) {
            ok(line);
        } else {
            fail(line);
        }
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
