package lazuria.tests.accept.guest.together;

import java.util.List;
import lazuria.multiplayer.game.server.Host;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * Two guests and Thaumcraft's travelling trunk, whose store no block holds: whatever changes in it or in a guest's own
 * inventory while it is open, by clicks, by the other guest, by the trunk itself that takes in what lies near, each guest's
 * screen shows what the host has. A plain chest goes the same way first.
 */
final class TrunkPlay extends Script {
    private static final int STONE = 4;
    private static final int TRUNK = own(243);
    private static final int UPGRADE = own(2657);
    private static final int GREEDY = 1;
    private static final int ROW = -9;
    private static final int CHEST_X = -3;
    /** A click's answer and what it changed have come by then. */
    private static final int SETTLED = 5;
    private final Mate a;
    private final Mate b;

    TrunkPlay(Host host, List<Mate> mates) {
        super(host, mates);
        a = mates.get(0);
        b = mates.get(1);
        if (Boolean.getBoolean("accept.again")) {
            join(a, 0.5, -1.5);
            join(b, 2.5, -1.5);
            rest(70);
            again();
            return;
        }
        then(this::floor);
        join(a, 0.5, -1.5);
        join(b, 2.5, -1.5);
        then(this::floor);
        rest(70);
        then(() -> world.setBlock(CHEST_X, Y, 1, 54, 0));
        scenes("the chest", () -> {
            a.act("use " + CHEST_X + " " + Y + " 1 1");
            a.act("declare");
        }, () -> {
            b.act("use " + CHEST_X + " " + Y + " 1 1");
            b.act("declare");
        });
        then(() -> {
            a.act("close");
            b.act("close");
            new HostedGame(host, a).give(0, new int[] {TRUNK, 7, 1});
            a.act("select 0");
        });
        rest(3);
        then(() -> a.act("use 1 " + (Y - 1) + " 0 1"));
        rest(20);
        scenes("the trunk", () -> opens(a), () -> opens(b));
        then(() -> a.act("close"));
        wind();
        greedy();
    }

    /** With its upgrade the trunk takes in what lies near, also while a guest looks into it. */
    private void greedy() {
        then(() -> {
            a.act("close");
            clear();
            has(a, 9, 10);
            new HostedGame(host, a).give(0, new int[] {UPGRADE, GREEDY, 1});
            a.act("select 0");
        });
        rest(3);
        then(() -> {
            Entity trunk = trunk();
            stand(a, trunk.x + 1.5, trunk.z); // within a hand's reach, or its own client alone takes the upgrade as set
            a.act("interact " + trunk.x + " " + (trunk.y + 0.4) + " " + trunk.z);
        });
        rest(3);
        then(() -> {
            told(a.player().inventory.items[0] == null, "the trunk takes the greedy upgrade");
            opens(a);
        });
        settled(a, "the trunk open once more");
        then(() -> {
            click(a, find(a, STONE, own(a)), 0, false);
            click(a, -999, 0, false);
        });
        settled(a, "having thrown ten stones out of the trunk's screen");
        rest(80);
        then(() -> {
            int left = 0;
            for (Object o : host.world.entities) {
                left += o instanceof ItemEntity && ((ItemEntity) o).item.id == STONE ? ((ItemEntity) o).item.size : 0;
            }
            System.out.println("PLAY note four seconds later " + left + " stones lie on the ground, the trunk holds " + holds(a));
        });
        settled(a, "the trunk having taken in what lay near it");
        then(() -> {
            told(holds(a) >= 10, "a greedy trunk takes in what lies near it: " + holds(a));
            a.act("close");
            clear();
            has(a, 8, 7);
            opens(a);
        });
        rest(3);
        then(() -> {
            click(a, last(a), 0, false);
            click(a, own(a) - 1, 0, false);
            a.act("close");
        });
        rest(3);
        then(() -> new HostedGame(host, a).give(8, null));
    }

    /** A seal of two runes of air blows stones straight along its row, wherever the trunk stands. */
    private void wind() {
        then(() -> {
            for (int x = -12; x <= 12; x++) {
                for (int z = -12; z <= -4; z++) {
                    for (int y = Y - 1; y < Y + 4; y++) {
                        world.setBlock(x, y, z, y < Y ? 1 : 0, 0);
                    }
                }
            }
            world.setBlock(-9, Y, ROW, 1, 0);
            stand(a, -8.5, ROW + 2.5);
        });
        rest(4);
        for (String item : new String[] {own(2658) + ":0", own(2659) + ":1", own(2659) + ":1"}) {
            then(() -> {
                String[] f = item.split(":");
                new HostedGame(host, a).give(0, new int[] {Integer.parseInt(f[0]), Integer.parseInt(f[1]), 1});
                a.act("select 0");
            });
            rest(3);
            then(() -> a.act("use " + (item.equals(own(2658) + ":0") ? -9 + " " + Y + " " + ROW + " 5" : -8 + " " + Y + " " + ROW + " 1")));
            rest(3);
        }
        for (int time = 0; time < 10; time++) {
            if (time == 4) { // its owner stands beside the row's end, and the trunk comes to it
                then(() -> stand(a, 1.5, ROW + 3.5));
                rest(200);
            }
            blown(time < 4 && time % 2 == 0 ? a : b, time);
        }
    }

    private void blown(Mate mate, int time) {
        ItemEntity[] stone = new ItemEntity[1];
        StringBuilder way = new StringBuilder();
        then(() -> {
            clear();
            has(mate, 0, 1);
            mate.act("select 0");
            if (mate == a) {
                stand(b, 0.5, 6.5);
            }
            stand(mate, -6.5, ROW + 0.5);
            mate.act("aim -6.5 " + (Y - 1) + " " + (ROW + 0.5));
        });
        rest(3);
        then(() -> {
            java.util.Set<Object> before = new java.util.HashSet<>(host.world.entities);
            mate.act("drop");
            for (Object o : host.world.entities) {
                stone[0] = o instanceof ItemEntity && !before.contains(o) ? (ItemEntity) o : stone[0];
            }
            stand(mate, -6.5, ROW + 3.0);
            Entity trunk = trunk();
            way.append(String.format(" (the trunk at %.1f,%.1f)", trunk.x, trunk.z));
        });
        for (int i = 0; i < 16; i++) {
            then(() -> way.append(stone[0] == null ? "none" : String.format(" %.1f,%.1f", stone[0].x, stone[0].z)));
            rest(5);
        }
        then(() -> {
            Entity trunk = trunk();
            boolean straight = stone[0] != null && stone[0].x > -4.0 && Math.abs(stone[0].z - ROW - 0.5) < 1.0;
            told(straight, "stone " + time + " of " + mate.name + " goes" + way + (stone[0] != null && stone[0].removed ? " (gone)" : "")
                    + ", the trunk at " + String.format("%.1f,%.1f", trunk.x, trunk.z));
        });
    }

    private Entity trunk() {
        for (Object o : host.world.entities) {
            if (o.getClass().getName().endsWith("EntityTravelingTrunk")) {
                return (Entity) o;
            }
        }
        throw new IllegalStateException("no trunk stands there");
    }

    /** The host started again: the trunk stands there, opens to its owner and to the other, and holds what it held. */
    private void again() {
        for (Mate mate : new Mate[] {a, b}) {
            then(() -> {
                Entity trunk = trunk();
                System.out.println("PLAY note the trunk at " + trunk.x + " " + trunk.y + " " + trunk.z);
                stand(mate, trunk.x + 1.5, trunk.z);
            });
            rest(60);
            then(() -> opens(mate));
            settled(mate, "the trunk after the host's restart, open to " + mate.name);
            then(() -> {
                ItemStack in = ((InventorySlot) mate.player().menu.slots.get(own(mate) - 1)).getItem();
                told(in != null && in.id == STONE && in.size == 7 && holds(mate) >= 17, "it holds what it held: " + holds(mate) + ", " + in);
                mate.act("close");
            });
            rest(3);
        }
    }

    /** The same for each store: the guest's own clicks and key, then the other guest's. */
    private void scenes(String store, Act openA, Act openB) {
        then(() -> {
            a.act("close");
            clear();
            has(a, 8, 12);
            openA.run();
        });
        rest(3);
        then(() -> {
            click(a, last(a), 0, false);
            click(a, 1, 1, false);
            click(a, 2, 0, false);
        });
        settled(a, store + ": one stone laid by the right button, eleven by the left");
        then(() -> click(a, 2, 0, true));
        settled(a, store + ": eleven taken back by a shift click");
        then(() -> {
            click(a, find(a, STONE, own(a)), 0, true);
            click(a, 1, 0, false);
            click(a, own(a), 0, false);
        });
        settled(a, store + ": all laid in by a shift click and one stack taken out");
        then(() -> {
            a.act("close");
            clear();
            has(a, 0, 5);
            a.act("select 0");
        });
        rest(3);
        then(() -> a.act("drop"));
        settled(a, store + ": a stone let fall by the key, " + store + " closed");
        then(openA::run);
        settled(a, store + ": opened after that");
        then(() -> {
            a.act("close");
            clear();
            has(a, 8, 12);
            openA.run();
        });
        rest(3);
        then(() -> {
            click(a, last(a), 0, false);
            click(a, 3, 0, false);
        });
        rest(SETTLED);
        then(openB::run);
        settled(b, store + ": the other guest looks in too");
        then(() -> {
            told(find(b, STONE, 0) >= 0, store + ": the other guest finds the stones");
            click(b, find(b, STONE, 0), 0, true);
        });
        settled(a, store + ": the first guest, as the other takes the stones");
        settled(b, store + ": the other guest, having taken them");
        then(() -> {
            a.act("close");
            b.act("close");
        });
        rest(3);
    }

    /** What the guest is shown at once and once all is told; only what stays wrong fails. */
    private void settled(Mate mate, String what) {
        String[] first = new String[1];
        then(() -> first[0] = seesOther(mate));
        rest(SETTLED);
        then(() -> {
            String now = seesOther(mate);
            told(now == null, what + (now == null ? "" : ", shown otherwise after " + SETTLED + " ticks: " + now)
                    + (first[0] == null ? "" : " (at once: " + first[0] + ")"));
        });
        rest(40);
        then(() -> {
            String late = seesOther(mate);
            if (late != null) {
                fail(what + ", shown otherwise after two seconds more: " + late);
            }
        });
    }

    private void opens(Mate mate) {
        Entity trunk = trunk();
        stand(mate, trunk.x + 1.5, trunk.z);
        mate.act("select 7"); // an empty hand
        mate.act("interact " + trunk.x + " " + (trunk.y + 0.4) + " " + trunk.z);
        mate.act("declare");
        if (mate.player().menu == mate.player().playerMenu) {
            fail("the trunk does not open to " + mate.name);
        }
    }

    private void clear() {
        for (Mate mate : mates) {
            for (int i = 0; i < 36; i++) {
                if (mate.player().inventory.items[i] != null) {
                    new HostedGame(host, mate).give(i, null);
                }
            }
        }
    }

    private void has(Mate mate, int slot, int count) {
        new HostedGame(host, mate).give(slot, new int[] {STONE, 0, count});
    }

    private static void click(Mate mate, int slot, int button, boolean shift) {
        mate.act("click " + slot + " " + button + " " + shift);
    }

    private static int own(Mate mate) {
        return mate.player().menu.slots.size() - 36;
    }

    /** The place of the ninth of the hotbar. */
    private static int last(Mate mate) {
        return mate.player().menu.slots.size() - 1;
    }

    private static int find(Mate mate, int id, int from) {
        for (int i = from; i < mate.player().menu.slots.size(); i++) {
            ItemStack stack = ((InventorySlot) mate.player().menu.slots.get(i)).getItem();
            if (stack != null && stack.id == id) {
                return i;
            }
        }
        return -1;
    }

    private static int holds(Mate mate) {
        int out = 0;
        for (int i = 0; i < own(mate); i++) {
            ItemStack stack = ((InventorySlot) mate.player().menu.slots.get(i)).getItem();
            out += stack != null && stack.id == STONE ? stack.size : 0;
        }
        return out;
    }

    private static void told(boolean good, String what) {
        if (good) {
            ok(what);
        } else {
            fail(what);
        }
    }
}
