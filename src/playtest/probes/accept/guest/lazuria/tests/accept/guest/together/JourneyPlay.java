package lazuria.tests.accept.guest.together;

import java.util.ArrayList;
import java.util.List;
import lazuria.multiplayer.game.guest.GuestPlayer;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;

/**
 * Two guests go to each dimension of the pack together ({@code guests125 --play=journey}): there they see one another, one
 * sets a chest, the other lays stones in it and the first takes them, one digs and both see the hole; then both go home.
 * At the end each stays in another dimension as the host stops, comes back in there, finds its chest as it was and goes
 * home to the other ({@code accept.again}).
 */
final class JourneyPlay extends Script {
    private static final int CHEST = 54;
    private static final int STONE = 4;
    private static final int LAID = 12;
    private static final int KEPT = 7;
    private static final int PICKAXE = 278;
    private final Mate a;
    private final Mate b;

    JourneyPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        List<Integer> all = dimensions();
        if (Boolean.getBoolean("accept.again")) {
            for (Mate mate : mates) {
                then(() -> mate.ask("join"));
                until(2400, mate::arrived, () -> {
                    throw new IllegalStateException(mate.name + " did not come in");
                });
            }
            rest(80);
            then(() -> kept(a, all.get(0)));
            then(() -> kept(b, all.get(all.size() - 1)));
            for (Mate mate : mates) {
                go(mate, 0);
            }
            home();
            return;
        }
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 3.5, -1.5);
        then(this::floor);
        for (int number : all) {
            go(a, number);
            go(b, number);
            then(() -> there(number));
            go(a, 0);
            go(b, 0);
            home();
        }
        stay(a, all.get(0));
        stay(b, all.get(all.size() - 1));
    }

    private static List<Integer> dimensions() {
        List<Integer> out = new ArrayList<>(java.util.Collections.singletonList(-1));
        try {
            for (Object each : (List<?>) Class.forName("DimensionBase").getField("list").get(null)) {
                int number = each.getClass().getField("number").getInt(each);
                if (number != 0 && !out.contains(number)) {
                    out.add(number);
                }
            }
        } catch (ReflectiveOperationException none) {
            System.out.println("PLAY note no mod with dimensions of its own: " + none);
        }
        System.out.println("PLAY note dimensions " + out);
        return out;
    }

    /** As a mod's tick or item takes it there; then it stands on a place made level for it, the same for both. */
    private void go(Mate mate, int number) {
        then(() -> {
            GuestPlayer p = mate.player();
            mate.act("close");
            host.as(p, () -> {
                try {
                    if (number == -1 || p.dimension == -1) {
                        host.mc.changeDimension();
                    } else {
                        Class.forName("DimensionBase").getMethod("usePortal", int.class).invoke(null, number);
                    }
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            });
        });
        for (int i = 0; i < 60; i++) { // held there until its land is there
            then(() -> {
                GuestPlayer p = mate.player();
                p.health = 20;
                p.fallDistance = 0.0F;
                if (number != 0) {
                    level(p);
                } else if (p.dimension == 0) {
                    floor(); // the portal it came by may stand right there, and would take it back
                }
                new HostedGame(host, mate).stand(mate == a ? 0.5 : 3.5, Y, -1.5, 0.0F, 30.0F);
            });
            rest(1);
        }
        then(() -> {
            GuestPlayer p = mate.player();
            if (p.dimension != number || !mate.act("dimension").equals(String.valueOf(p.world.dimension.id)) || p.health <= 0) {
                fail(mate.name + " sent to dimension " + number + " is in " + p.dimension + ", its client in "
                        + mate.act("dimension") + ", health " + p.health);
            }
        });
    }

    private static void level(GuestPlayer p) {
        for (int x = -4; x <= 7; x++) {
            for (int z = -5; z <= 4; z++) {
                for (int y = Y - 1; y < Y + 4; y++) {
                    int is = p.world.getBlock(x, y, z);
                    if (y < Y ? is != 1 : is != 0 && is != CHEST) {
                        p.world.setBlock(x, y, z, y < Y ? 1 : 0);
                    }
                }
            }
        }
    }

    private void there(int number) {
        String where = "dimension " + number + " " + a.player().world.dimension.getClass().getSimpleName();
        seen(where);
        lay(a, 0);
        rest(5);
        then(() -> {
            stands(where + ", the chest", 0, Y, 1);
            java.util.Arrays.fill(a.player().inventory.items, null);
            a.act("hold -");
            give(b, 0, STONE, LAID);
            a.act("use 0 " + Y + " 1 1");
            b.act("use 0 " + Y + " 1 1");
        });
        rest(3); // the game's own chest opens as the host's word comes
        then(() -> b.act("click " + slot(b, STONE) + " 0 true"));
        rest(3);
        then(() -> {
            String other = seesOther(b);
            String others = seesOther(a);
            a.act("click 0 0 true");
            b.act("close");
            a.act("close");
            int got = held(a, STONE);
            check(where + ": " + b.name + " laid " + LAID + " stones in the chest, " + a.name + " took " + got + (other == null
                    && others == null ? "" : ", but one sees " + other + " " + others), got == LAID && other == null && others == null);
            give(b, 0, PICKAXE, 1);
            b.act("startmining 3 " + (Y - 1) + " 0 1");
        });
        until(200, () -> {
            b.act("mining 3 " + (Y - 1) + " 0 1");
            return b.player().world.getBlock(3, Y - 1, 0) == 0;
        }, () -> fail(where + ": " + b.name + " does not dig a stone in 200 ticks"));
        rest(10);
        then(() -> {
            b.act("stopmining");
            stands(where + ", the hole", 3, Y - 1, 0);
            a.player().inventory.items[0] = null;
            a.act("hold -");
            b.act("hold -");
            b.player().inventory.items[0] = null;
        });
        rest(3);
    }

    /** The guest sets a chest before it. */
    private void lay(Mate mate, int x) {
        then(() -> {
            if (mate.player().world.getBlock(x, Y, 1) != CHEST) {
                give(mate, 0, CHEST, 1);
                mate.act("use " + x + " " + (Y - 1) + " 1 1");
            }
        });
        rest(3);
    }

    private void seen(String where) {
        String mine = a.act("entities");
        String others = b.act("entities");
        boolean both = mine.contains("player:" + b.name + "@3,-2") && others.contains("player:" + a.name + "@0,-2");
        check(where + ": each sees the other" + (both ? "" : ": the host has them at " + at(a) + " and " + at(b) + ", they see "
                + players(mine) + " and " + players(others)), both);
    }

    private static String at(Mate mate) {
        GuestPlayer p = mate.player();
        return p.x + "," + p.y + "," + p.z + " in " + p.dimension;
    }

    private static String players(String entities) {
        return java.util.Arrays.stream(entities.split(" ")).filter(each -> each.startsWith("player:"))
                .collect(java.util.stream.Collectors.toList()).toString();
    }

    private void stands(String what, int x, int y, int z) {
        BlockEntity entity = a.player().world.getBlockEntity(x, y, z);
        String hosts = a.player().world.getBlock(x, y, z) + ":" + a.player().world.getBlockMetadata(x, y, z) + " "
                + (entity == null ? "none" : entity.getClass().getName());
        for (Mate mate : mates) {
            String shown = mate.act("stands " + x + " " + y + " " + z);
            check(what + ": " + mate.name + " sees " + shown, shown.equals(hosts));
        }
    }

    private void home() {
        rest(20);
        then(() -> seen("home again"));
    }

    /** The guest is away as the host stops, its chest there with stones in it. */
    private void stay(Mate mate, int number) {
        then(() -> java.util.Arrays.fill(mate.player().inventory.items, null));
        go(mate, number);
        lay(mate, mate == a ? 2 : 4);
        then(() -> {
            Inventory chest = (Inventory) mate.player().world.getBlockEntity(mate == a ? 2 : 4, Y, 1);
            chest.setItem(0, new ItemStack(STONE, KEPT, 0));
            give(mate, 1, STONE, KEPT);
        });
        rest(20);
    }

    private void kept(Mate mate, int number) {
        GuestPlayer p = mate.player();
        int x = mate == a ? 2 : 4;
        check("started again: " + mate.name + " is in dimension " + p.dimension + ", its client in " + mate.act("dimension") + ", at "
                + mate.act("where"), p.dimension == number && mate.act("dimension").equals(String.valueOf(p.world.dimension.id))
                && Math.abs(p.y - Y) < 0.1);
        mate.act("use " + x + " " + Y + " 1 1");
        rest(3);
        then(() -> mate.act("click 0 0 true"));
        rest(3);
        then(() -> {
            String other = seesOther(mate);
            mate.act("close");
            int got = held(mate, STONE);
            check("started again: " + mate.name + " has the stones it held and those of its chest there, " + got + (other == null
                    ? "" : ", but sees " + other), got == 2 * KEPT && other == null);
        });
    }

    private static int slot(Mate mate, int id) {
        for (int i = 0; i < mate.player().menu.slots.size(); i++) {
            ItemStack stack = ((net.minecraft.inventory.slot.InventorySlot) mate.player().menu.slots.get(i)).getItem();
            if (stack != null && stack.id == id) {
                return i;
            }
        }
        return 0;
    }

    private static int held(Mate mate, int id) {
        int out = 0;
        for (ItemStack stack : mate.player().inventory.items) {
            out += stack != null && stack.id == id ? stack.size : 0;
        }
        return out;
    }

    private void give(Mate mate, int slot, int id, int count) {
        new HostedGame(host, mate).give(slot, new int[] {id, 0, count});
        mate.act("select 0");
    }

    private static void check(String what, boolean holds) {
        if (holds) {
            ok("journey: " + what);
        } else {
            fail("journey: " + what);
        }
    }
}
