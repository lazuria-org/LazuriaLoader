package lazuria.tests.accept.guest.together.evening;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.entity.Entity;

/**
 * The first evening with Thaumcraft: crystals dug, a crucible whose vis runs through a conduit to an infuser, a detector,
 * a wand and a seal of it, and the research of two tables that leads to a dark infuser and the travelling trunk.
 */
final class ThaumLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] CRUCIBLE = {16, Y, -16};
    private static final int[] CONDUIT = {17, Y, -16};
    private static final int[] INFUSER = {17, Y, -17};
    /** Against the crucible: it takes pure vis and taint, and a conduit full of the one lets none of the other through. */
    private static final int[] DARK = {16, Y, -17};
    private static final List<int[]> TABLES = Arrays.asList(new int[] {15, Y, -21}, new int[] {17, Y, -21}, new int[] {19, Y, -21},
            new int[] {21, Y, -21});
    private static final int WALL = 12;
    private static final int ROW = -23;
    private static final int[] FIRE = {21, Y, -14};
    private static final int KINDS = 6;
    private static final int TRUNK = 21;
    private static final int DARK_INFUSER = 37;
    private static final int USE = -99;
    private static final String GOLD = "266:0";
    private static final String REDSTONE = "331:0";
    private static final String SOUL_SAND = "88:0";
    private static final String KNOWN = "kept thaumcraft.api.ThaumCraftApi Research";

    @Override
    public String name() {
        return "thaumcraft";
    }

    @Override
    public String needs() {
        return "mod_ThaumCraft";
    }

    @Override
    public void build(Workshop w) {
        ThaumBench b = new ThaumBench(w, CRUCIBLE);
        crystals(b);
        String conduit = ThaumBench.of("blockAppFragile", 0);
        String table = ThaumBench.of("blockAppStone", 4);
        w.stand(0.5, 0.5);
        w.make(ThaumBench.of("blockAppMetal", 0), 1);
        w.make(conduit, 4);
        w.make(ThaumBench.of("blockAppStone", 1), 1);
        w.make(table, TABLES.size());
        near(w);
        w.set(ThaumBench.of("blockAppMetal", 0), CRUCIBLE[0], Y, CRUCIBLE[2]);
        for (int x = 17; x <= 19; x++) {
            w.set(conduit, x, Y, CRUCIBLE[2]);
        }
        w.set(ThaumBench.of("blockAppStone", 1), INFUSER[0], Y, INFUSER[2]);
        first(b);
        seal(b);
        w.stand(17.5, -19.0);
        for (int[] at : TABLES) {
            w.set(table, at[0], Y, at[2]);
        }
        discoveries(b);
        trunk(b);
        near(w);
        for (int i = 0; i < 2; i++) { // left half done for the host's restart
            w.fill(INFUSER, 2 + i, i == 0 ? crystal(2) : wood(), 1);
        }
        w.h.rest(60);
        w.h.then(() -> w.h.note("left at work: " + ThaumBench.held(null, "infuserCookTime", w.h.world().getBlockEntity(INFUSER[0], Y,
                INFUSER[2])) + " of a wand, the crucible holds " + b.vis()));
    }

    @Override
    public void again(Workshop w) {
        ThaumBench b = new ThaumBench(w, CRUCIBLE);
        Hands h = w.h;
        h.then(() -> {
            for (int guest = 0; guest < 2; guest++) {
                known(h, guest, "after the restart");
            }
        });
        near(w);
        b.renew(CONDUIT);
        String wand = ThaumBench.of("itemWandWater", 0);
        b.infuse(INFUSER, wand, 1, 0);
        h.then(() -> w.takes(Workshop.OTHER, INFUSER, wand));
        h.rest(2);
        quench(b, Workshop.OTHER);
        push(b, Workshop.OTHER);
        opens(b, Workshop.BUILDER, true);
    }

    private static String crystal(int kind) {
        return ThaumBench.of("itemCrystals", kind);
    }

    private static String wood() {
        return ThaumBench.of("itemComponents", 4);
    }

    private static void near(Workshop w) {
        w.stand(17.5, -13.5);
    }

    /** The crystals grow on stone, as the world has them; the builder digs them with an iron pick. */
    private static void crystals(ThaumBench b) {
        Workshop w = b.w;
        Hands h = w.h;
        int ore = Workshop.split(ThaumBench.of("blockOreCrystals", 0))[0];
        w.make("257:0", 1);
        w.stand(18.5, -10.5);
        h.then(() -> h.stand(Workshop.OTHER, 10.5, Y, -8.5)); // or it picks up what the builder digs
        for (int kind = 0; kind < KINDS; kind++) {
            int[] at = {16 + kind, Y, -12};
            int meta = kind;
            h.then(() -> h.scene(at[0], at[1], at[2], ore, meta));
            h.rest(5);
            h.then(() -> {
                w.seen(at[0], at[1], at[2]);
                w.hold(b.tool());
            });
            w.dig(at[0], at[1], at[2], 400);
            h.rest(12);
            h.then(() -> h.stand(Workshop.BUILDER, at[0] + 0.5, Y, at[2] + 0.5));
            h.rest(20);
            h.then(() -> h.stand(Workshop.BUILDER, at[0] + 0.5, Y, at[2] + 2.0));
        }
        h.then(() -> {
            StringBuilder dug = new StringBuilder();
            for (int kind = 0; kind < KINDS; kind++) {
                dug.append(' ').append(w.has(crystal(kind)));
                if (w.has(crystal(kind)) != 2) { // as many as an ore holds
                    h.fail(w.has(crystal(kind)) + " crystals of kind " + kind + " out of the ore");
                }
                w.book.raw(crystal(kind), 2); // a cave has more of them
            }
            w.book.reckon();
            h.ok("crystals dug, of each kind" + dug);
        });
    }

    /** Enchanted wood, a detector for the other player, a wand of water, used, and what a seal takes. */
    private static void first(ThaumBench b) {
        Workshop w = b.w;
        Hands h = w.h;
        b.infuse(INFUSER, wood(), 12, 3, crystal(0), "17:0");
        b.take(INFUSER, wood());
        w.stand(0.5, 0.5);
        w.make("345:0", 1);
        near(w);
        String detector = ThaumBench.of("itemVisDetector", 0);
        b.infuse(INFUSER, detector, 1, 1, crystal(0), "345:0", GOLD);
        h.then(() -> {
            if (w.takes(Workshop.OTHER, INFUSER, detector) == 1 && b.inHand(Workshop.OTHER, detector)) {
                h.ok("the other player took the detector out of the infuser");
            } else {
                h.fail("the other player has no detector");
            }
        });
        String wand = ThaumBench.of("itemWandWater", 0);
        b.infuse(INFUSER, wand, 1, 1, crystal(2), wood());
        b.take(INFUSER, wand);
        quench(b, Workshop.BUILDER);
    }

    /** A fire on netherrack, put out by the wand of water in that guest's hand. */
    private static void quench(ThaumBench b, int guest) {
        Hands h = b.h;
        String wand = ThaumBench.of("itemWandWater", 0);
        h.then(() -> {
            h.scene(FIRE[0], Y - 1, FIRE[2], 87, 0);
            h.scene(FIRE[0], Y, FIRE[2], 51, 0);
            h.stand(guest, FIRE[0] + 0.5, Y, FIRE[2] + 3.0);
            if (guest == Workshop.BUILDER) {
                b.w.hold(wand);
            } else {
                b.inHand(guest, wand);
            }
        });
        h.rest(5);
        h.then(() -> h.act(guest, "aim " + (FIRE[0] + 0.5) + " " + (Y + 0.2) + " " + (FIRE[2] + 0.5)));
        h.rest(3);
        h.then(() -> {
            if (h.world().getBlock(FIRE[0], Y, FIRE[2]) != 51) {
                h.fail("no fire burns for the wand");
            }
            h.act(guest, "key " + USE + " true");
        });
        h.rest(60);
        h.then(() -> {
            h.act(guest, "key " + USE + " false");
            int left = h.world().getBlock(FIRE[0], Y, FIRE[2]);
            if (left == 51) {
                h.fail("guest " + guest + "'s wand of water leaves the fire burning");
            } else {
                h.ok("guest " + guest + " puts a fire out with a wand it was infused: " + left);
            }
        });
    }

    /** A seal on a wall with two runes of air blows away what lies before it. */
    private static void seal(ThaumBench b) {
        Workshop w = b.w;
        Hands h = w.h;
        String nitor = ThaumBench.of("itemComponents", 10);
        String rune = ThaumBench.of("itemRunicEssence", 1);
        String seal = ThaumBench.of("itemSeal", 0);
        near(w);
        b.infuse(INFUSER, nitor, 1, 1, "348:0", REDSTONE);
        b.take(INFUSER, nitor);
        b.infuse(INFUSER, rune, 2, 1, crystal(1), GOLD, nitor);
        b.take(INFUSER, rune);
        b.infuse(INFUSER, seal, 1, 1, GOLD, REDSTONE);
        b.take(INFUSER, seal);
        w.stand(14.5, -20.5);
        h.then(() -> w.have("4:0", 2));
        w.set("4:0", WALL, Y, ROW);
        for (String each : new String[] {seal, rune, rune}) {
            h.then(() -> {
                w.hold(each);
                boolean first = each.equals(seal);
                h.use(Workshop.BUILDER, first ? WALL : WALL + 1, Y, ROW, first ? 5 : 1);
            });
            h.rest(4);
        }
        h.then(() -> w.seen(WALL + 1, Y, ROW));
        push(b, Workshop.BUILDER);
    }

    /** Another than the trunk's owner does it once there is one: a trunk pulls to it what lies within three blocks. */
    private static void push(ThaumBench b, int guest) {
        Hands h = b.h;
        double z = ROW + 0.5;
        double[] from = new double[1];
        Entity[] stone = new Entity[1];
        h.then(() -> {
            if (b.w.has(guest, "4:0") == 0) {
                h.give(guest, 6, new int[] {4, 0, 1});
            }
            b.inHand(guest, "4:0");
            h.stand(guest, WALL + 2.5, Y, z);
            h.act(guest, "aim " + (WALL + 2.5) + " " + (Y - 1) + " " + z);
        });
        h.rest(3); // a client tells the host which slot it holds in its next tick
        h.then(() -> {
            java.util.Set<Object> before = new java.util.HashSet<>(h.world().entities);
            h.act(guest, "drop");
            for (Object o : h.world().entities) { // not one that lies there from the time before
                stone[0] = o instanceof net.minecraft.entity.ItemEntity && !before.contains(o) ? (Entity) o : stone[0];
            }
            h.stand(guest, WALL + 2.5, Y, ROW + 3.0);
            if (stone[0] == null) {
                h.fail("no stone falls out of guest " + guest + "'s hand");
                return;
            }
            from[0] = stone[0].x;
        });
        h.rest(80);
        h.then(() -> {
            if (stone[0] == null) {
                return;
            }
            String way = "guest " + guest + "'s stone from " + from[0] + " to " + stone[0].x + "," + stone[0].z;
            if (stone[0].x > from[0] + 2.0 && Math.abs(stone[0].z - z) < 1.0) {
                h.ok("the seal blows " + way);
            } else {
                h.fail("the seal does not blow straight: " + way + (stone[0].removed ? ", it is gone" : ""));
            }
        });
    }

    /** Two tables think of enchanted wood, two of bones, until both discoveries are made. */
    private static void discoveries(ThaumBench b) {
        Workshop w = b.w;
        Hands h = w.h;
        near(w);
        b.infuse(INFUSER, wood(), 40, 10, crystal(0), "17:0");
        b.take(INFUSER, wood());
        w.stand(0.5, 0.5);
        w.make("47:0", 32);
        w.make("339:0", 256);
        h.then(() -> {
            w.book.raw(ThaumBench.of("itemComponents", 1), 5); // a brainy zombie drops it
            w.book.raw("339:0", 1); // once made, more of the same
            w.book.raw("47:0", 1);
            w.book.raw(wood(), 1);
            w.book.reckon();
        });
        w.stand(17.5, -19.0);
        List<Integer> sought = Arrays.asList(TRUNK, DARK_INFUSER);
        h.then(() -> b.research(TABLES, sought));
        h.then(() -> {
            w.open(Workshop.OTHER, TABLES.get(1));
            String other = h.seesOther(Workshop.OTHER);
            h.act(Workshop.OTHER, "close");
            if (other == null) {
                h.ok("the other player sees the research the builder laid");
            } else {
                h.fail("the other player sees another research: " + other);
            }
        });
        int[] ticks = {0};
        h.until(72000, () -> {
            if (ticks[0]++ % 40 == 0) {
                b.research(TABLES, sought);
            }
            return ThaumBench.known().containsAll(sought);
        }, () -> h.fail("no discovery of " + sought + " by playing, known is " + ThaumBench.known()));
        int[] late = {0};
        h.until(200, () -> knows(h, Workshop.BUILDER) || late[0]++ < 0, () -> { });
        h.then(() -> h.note("the builder's client knows it " + late[0] + " ticks after the host"));
        h.then(() -> {
            h.note("research took " + ticks[0] + " ticks at " + TABLES.size() + " tables");
            known(h, Workshop.BUILDER, "whose friend read it");
            known(h, Workshop.OTHER, "who read it");
        });
    }

    private static boolean knows(Hands h, int guest) {
        List<String> all = Arrays.asList(h.act(guest, KNOWN).replaceAll("[\\[\\] ]", "").split(","));
        return all.contains("" + TRUNK) && all.contains("" + DARK_INFUSER);
    }

    private static void known(Hands h, int guest, String which) {
        String known = h.act(guest, KNOWN);
        if (knows(h, guest)) {
            h.ok("guest " + guest + ", " + which + ", knows the trunk and the dark infuser: " + known);
        } else {
            h.fail("guest " + guest + ", " + which + ", knows only " + known);
        }
    }

    private static void trunk(ThaumBench b) {
        Workshop w = b.w;
        Hands h = w.h;
        near(w);
        b.infuse(INFUSER, wood(), 12, 3, crystal(0), "17:0");
        b.take(INFUSER, wood());
        w.stand(0.5, 0.5);
        w.make("44:0", 1);
        h.then(() -> {
            w.have("49:0", 6);
            w.have("265:0", 2);
            w.have(crystal(5), 1);
        });
        String dark = ThaumBench.of("blockAppStone", 2);
        String o = "49:0";
        b.shape(dark, o, "44:0", o, "265:0", crystal(5), "265:0", o, o, o);
        near(w);
        b.renew(CONDUIT);
        w.set(dark, DARK[0], Y, DARK[2]);
        String flesh = ThaumBench.of("itemComponents", 19);
        b.infuse(DARK, 1, flesh, 1, 1, SOUL_SAND, SOUL_SAND, SOUL_SAND, SOUL_SAND, SOUL_SAND);
        b.take(DARK, flesh);
        String chest = ThaumBench.of("blockAppFragile", 7);
        List<String> cells = new ArrayList<>(java.util.Collections.nCopies(9, wood()));
        cells.set(4, flesh);
        b.shape(chest, cells.toArray(new String[0]));
        w.stand(20.5, -18.5);
        h.then(() -> {
            w.hold(chest);
            h.use(Workshop.BUILDER, 22, Y - 1, -19, 1);
        });
        h.rest(20);
        opens(b, Workshop.BUILDER, false);
        opens(b, Workshop.OTHER, true);
    }

    /** That guest clicks the trunk and looks in; the first time the builder leaves a stone there. */
    private static void opens(ThaumBench b, int guest, boolean holds) {
        Workshop w = b.w;
        Hands h = w.h;
        h.then(() -> {
            Entity trunk = trunk(h);
            if (trunk == null || !h.act(1 - guest, "entities").contains("EntityTravelingTrunk")) {
                h.fail("the trunk is " + (trunk == null ? "not in the world" : "not seen by guest " + (1 - guest)));
                return;
            }
            h.act(guest, "close");
            if (!holds) {
                w.have("4:0", 3);
            }
            w.emptyHand(guest);
            h.stand(guest, trunk.x, Y, trunk.z + 1.5); // the free side: crucible and conduits lie north
        });
        h.rest(60); // the trunk walks to its owner, and a client sees it some ticks late
        h.then(() -> {
            Entity trunk = trunk(h);
            if (trunk == null) {
                return;
            }
            h.stand(guest, trunk.x, Y, trunk.z + 1.5); // the free side: crucible and conduits lie north
            String hit = h.act(guest, "interact " + trunk.x + " " + (trunk.y + 0.4) + " " + trunk.z);
            h.act(guest, "declare");
            if (h.player(guest).menu == h.player(guest).playerMenu) {
                h.fail("the trunk does not open to guest " + guest + ": it is at " + trunk.x + " " + trunk.y + " " + trunk.z
                        + ", the click hits " + hit + ", the guest sees " + h.act(guest, "entities"));
                return;
            }
            if (!holds) {
                w.put("4:0", 0, 3, w.own(guest));
                w.putBack(w.own(guest));
            }
            net.minecraft.item.ItemStack in = ((net.minecraft.inventory.slot.InventorySlot) h.player(guest).menu.slots.get(0)).getItem();
            String other = h.seesOther(guest);
            h.act(guest, "close");
            if (in != null && in.id == 4 && in.size == 3 && other == null) {
                h.ok("guest " + guest + " finds three stones in the trunk");
            } else {
                h.fail("guest " + guest + " finds " + in + " in the trunk" + (other == null ? "" : ", shown otherwise: " + other));
            }
        });
        h.rest(10);
    }

    private static Entity trunk(Hands h) {
        for (Object o : h.world().entities) {
            if (o.getClass().getName().endsWith("EntityTravelingTrunk")) {
                return (Entity) o;
            }
        }
        return null;
    }
}
