package lazuria.tests.accept.guest.together;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.item.ItemStack;

/**
 * Two guests with Thaumcraft, each with what is a player's own in it: the aura its goggles and detector show, where it
 * stands; a charm of life each; the block each one's wand of equal trade gives; the mask of one. And what is the
 * world's: a discovery one makes, which the other knows too, also once it left and came back and after the host started
 * again. Two research tables work beside each other. The numbers are Thaumcraft's alone in the game.
 */
final class ThaumPlay extends Script {
    private static final String MOD = "mod_ThaumCraft";
    private static final int CHARM = 2678;
    private static final int TRADE = 2744;
    private static final int FAR = 40;
    private final Mate a;
    private final Mate b;

    ThaumPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 2.5, -1.5);
        then(this::floor);
        if (Boolean.getBoolean("accept.again")) {
            rest(60);
            then(() -> {
                knows(a, "after the host's restart one guest knows it");
                knows(b, "after the host's restart the other does");
            });
            return;
        }
        tables();
        charms();
        trades();
        mask();
        discovery();
        auras();
    }

    private static void give(Mate mate, int slot, int id, int damage, int count) {
        ItemStack[] items = slot < 36 ? mate.player().inventory.items : mate.player().inventory.armor;
        items[slot % 36] = new ItemStack(id, count, damage);
    }

    private void empty() {
        for (Mate mate : mates) {
            Arrays.fill(mate.player().inventory.items, null);
            Arrays.fill(mate.player().inventory.armor, null);
        }
    }

    private void tables() {
        then(() -> {
            for (int i = 0; i < 2; i++) {
                world.setBlock(4 * i, Y, 1, 244, 4);
                world.put(4 * i, Y, 1, 0, new int[] {2691, i, 8});
                world.put(4 * i, Y, 1, 3, new int[] {339, 0, 8});
            }
            a.act("hold -");
            b.act("hold -");
            a.act("use 0 " + Y + " 1 1");
            b.act("use 4 " + Y + " 1 1");
        });
        rest(1500);
        then(() -> {
            for (int i = 0; i < 2; i++) {
                net.minecraft.inventory.Inventory table = (net.minecraft.inventory.Inventory) host.world.getBlockEntity(4 * i,
                        Y, 1);
                int made = 0;
                for (int slot = 4; slot < table.getSize(); slot++) {
                    made += table.getItem(slot) == null ? 0 : table.getItem(slot).size;
                }
                int paper = 8 - (table.getItem(3) == null ? 0 : table.getItem(3).size);
                Mate mate = mates.get(i);
                String other = seesOther(mate);
                told(mate.act("screen").endsWith("GuiResearcher") && made == paper && other == null, "the research table of "
                        + mate.name + " made " + made + " of " + paper + " papers" + (other == null ? "" : ", shown: " + other));
                mate.act("close");
            }
        });
        then(this::floor);
    }

    private void charms() {
        then(() -> {
            empty();
            for (Mate mate : mates) {
                give(mate, 9, CHARM, 0, 1);
                mate.player().health = 10;
            }
        });
        until(4000, () -> a.player().health >= 15 && b.player().health >= 15, () -> { });
        then(() -> {
            int[] worn = {a.player().inventory.items[9].getDamage(), b.player().inventory.items[9].getDamage()};
            String is = "health " + a.player().health + " and " + b.player().health + ", charms worn " + worn[0] + " and "
                    + worn[1];
            told(a.player().health >= 15 && b.player().health >= 15 && Math.abs(worn[0] - worn[1]) <= 1,
                    "a charm of life each heals its own player: " + is);
        });
    }

    private void trades() {
        then(() -> {
            empty();
            for (int x = -3; x <= 5; x++) {
                world.setBlock(x, Y, 1, x == 1 ? 0 : 4, 0);
            }
            world.setBlock(-3, Y, 3, 3, 0);
            world.setBlock(5, Y, 3, 12, 0);
            for (Mate mate : mates) {
                give(mate, 0, TRADE, 0, 1);
                give(mate, 5, 3, 0, 32);
                give(mate, 6, 12, 0, 32);
                mate.act("select 0");
            }
        });
        rest(3);
        then(() -> {
            sneaking(a, -3);
            sneaking(b, 5);
        });
        rest(3);
        then(() -> {
            a.act("use 0 " + Y + " 1 1");
            b.act("use 2 " + Y + " 1 1");
        });
        rest(120);
        then(() -> {
            String left = world.block(-1, Y, 1) + "," + world.block(0, Y, 1);
            String right = world.block(2, Y, 1) + "," + world.block(3, Y, 1);
            told(left.equals("3,3") && right.equals("12,12"), "each wand of equal trade gives its player's own block: "
                    + left + " for dirt, " + right + " for sand");
            told(held(a, 3) < 32 && held(a, 12) == 32 && held(b, 12) < 32 && held(b, 3) == 32,
                    "out of its own inventory: " + held(a, 3) + "/" + held(a, 12) + " and " + held(b, 3) + "/" + held(b, 12));
            told(a.act("blocks -3 " + Y + " 1 5").equals(b.act("blocks -3 " + Y + " 1 5")), "both see the same row");
        });
    }

    private static long held(Mate mate, int id) {
        return Arrays.stream(mate.player().inventory.items).filter(stack -> stack != null && stack.id == id)
                .mapToLong(stack -> stack.size).sum();
    }

    private static void sneaking(Mate mate, int x) {
        mate.act("sneak true");
        mate.act("use " + x + " " + Y + " 3 1");
        mate.act("sneak false");
    }

    private void mask() {
        then(() -> {
            empty();
            floor();
            stand(a, 0.5, -2.5);
            stand(b, 6.5, -2.5);
            give(a, 39, 2740, 0, 1);
            world.difficulty(1);
            world.spawn("Tainted Cow", 0.5, Y, 1.5);
        });
        rest(4);
        then(() -> a.act("aim 0.5 " + (Y + 0.6) + " 1.5"));
        until(2000, () -> a.player().inventory.armor[3] == null || a.player().inventory.armor[3].getDamage() > 0,
                () -> { });
        then(() -> {
            ItemStack mask = a.player().inventory.armor[3];
            told(mask == null || mask.getDamage() > 0, "the mask of one guest works on what it looks at: worn "
                    + (mask == null ? "out" : mask.getDamage()));
            for (Object o : host.world.entities.toArray()) {
                if (o instanceof MobEntity && o != a.player() && o != b.player()) {
                    ((MobEntity) o).remove();
                }
            }
        });
    }

    private void discovery() {
        then(() -> {
            empty();
            a.act("hold 2693:3*1");
            a.player().inventory.items[a.player().inventory.selectedSlot] = new ItemStack(2693, 1, 3);
        });
        rest(2);
        then(() -> a.act("useitem"));
        rest(30);
        then(() -> {
            a.act("close");
            knows(a, "the guest that made it knows a discovery");
            knows(b, "the other guest knows it");
        });
        then(() -> b.leave());
        rest(20);
        join(b, 2.5, -1.5);
        rest(40);
        then(() -> knows(b, "one that left and came back knows it still"));
    }

    private static void knows(Mate mate, String what) {
        String known = mate.act("kept thaumcraft.api.ThaumCraftApi Research");
        told(known.equals("[3]"), what + ": " + known);
    }

    private void auras() {
        then(() -> {
            empty();
            give(a, 9, 2666, 2, 1);
            give(a, 39, 2667, 0, 1);
            give(b, 9, 2666, 0, 1);
            stand(b, FAR + 0.5, 0.5);
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    world.setBlock(FAR + x, Y - 1, z, 1, 0);
                }
            }
            stand(b, FAR + 0.5, 0.5);
        });
        rest(400);
        then(() -> {
            shows(a, 0);
            shows(b, FAR >> 4);
            String gauges = a.act("kept " + MOD + " inventory 0") + a.act("kept " + MOD + " inventory 2") + " "
                    + b.act("kept " + MOD + " inventory 0") + b.act("kept " + MOD + " inventory 2");
            told(gauges.equals("21 0-1"), "each client draws the gauge its player carries: " + gauges);
        });
    }

    /** The aura the guest's client shows is the host's own of the chunk it stands in, or was within the last ticks. */
    private void shows(Mate mate, int chunk) {
        Map<?, ?> auras;
        try {
            java.lang.reflect.Field all = Kept.type(MOD).getDeclaredField("AuraHM");
            auras = (Map<?, ?>) all.get(null);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
        Object aura = auras.get(Arrays.asList(chunk, mate.player().chunkZ, (byte) 0));
        String shown = "";
        String held = "";
        for (String number : new String[] {"x", "vis", "taint"}) {
            shown += mate.act("kept " + MOD + " currentAura " + number) + " ";
            try {
                held += aura.getClass().getField(number).get(aura) + " ";
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        }
        String[] s = shown.split(" ");
        String[] h = held.split(" ");
        told(s.length == 3 && s[0].equals(h[0]) && Math.abs(Integer.parseInt(s[1]) - Integer.parseInt(h[1])) <= 30
                && Math.abs(Integer.parseInt(s[2]) - Integer.parseInt(h[2])) <= 30, mate.name + " is shown the aura of its"
                + " own chunk: " + shown + "where the host has " + held);
    }

    private static void told(boolean good, String what) {
        if (good) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
