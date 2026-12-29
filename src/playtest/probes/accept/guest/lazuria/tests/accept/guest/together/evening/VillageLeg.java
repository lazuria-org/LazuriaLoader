package lazuria.tests.accept.guest.together.evening;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.item.ItemStack;

/**
 * Millenaire: a village founded with its wand on land far from the workshop. The builder buys a thing of a villager in its
 * trade screen, which costs the price and is kept over the host's restart; the other player sees the villagers and what
 * they build.
 */
final class VillageLeg implements Leg {
    private static final int SITE = 300;
    private static final String WAND = "item.ml_villageWand";
    private static final String DENIER = "item.ml_denier";
    private static final int MONEY = 64;
    /** The first thing a new village has in store. */
    private static final String PARCHMENT = "3340:0";
    private static final int BUILDING = 6000;
    private final double[] place = {SITE + 0.5, 80.0, SITE + 0.5};
    private static final String SILVER = "item.ml_denier_argent";
    /** One of silver is so many denier. */
    private static final int CHANGE = 64;
    /** What was bought, by number and damage. */
    private String bought;

    @Override
    public String name() {
        return "village";
    }

    @Override
    public void build(Workshop w) {
        go(w);
        for (int i = 0; i < 6; i++) { // a wand founds none on land too steep
            int at = i;
            w.h.then(() -> {
                if (hall(w) != null) {
                    return;
                }
                int x = SITE + at % 3 * 24 - 24;
                int z = SITE + at / 3 * 24;
                int y = w.h.world().getHeight(x, z);
                w.h.stand(Workshop.BUILDER, x + 1.5, w.h.world().getHeight(x + 1, z), z + 0.5);
                w.h.scene(x, y, z, 49, 0);
                w.have(w.thing(WAND), 1);
                w.hold(w.thing(WAND));
                w.h.use(Workshop.BUILDER, x, y, z, 1);
                w.h.note("the wand at " + x + " " + y + " " + z + ": " + w.h.act(Workshop.BUILDER, "chat"));
            });
            w.h.rest(40);
        }
        w.h.rest(200);
        w.h.then(() -> told(w));
        trade(w);
        grow(w);
    }

    @Override
    public String[] keeps() {
        return new String[] {PARCHMENT};
    }

    @Override
    public void again(Workshop w) {
        go(w);
        w.h.then(() -> {
            told(w);
            w.h.note("the builder has " + money(w) + " denier and " + w.has(PARCHMENT) + " parchments");
            if (w.has(PARCHMENT) == 0) {
                w.h.fail("what the builder bought is gone after the start");
            }
        });
        trade(w);
    }

    private void go(Workshop w) {
        w.h.then(() -> {
            w.h.stand(Workshop.BUILDER, place[0], 120.0, place[2]);
            w.h.stand(Workshop.OTHER, place[0] + 3.0, 120.0, place[2]);
        });
        w.h.rest(10);
        for (int i = 0; i < 20; i++) { // held in the air until its land is there
            w.h.then(() -> {
                int y = w.h.world().getHeight(SITE, SITE);
                w.h.stand(Workshop.BUILDER, place[0], y > 0 ? y : 120.0, place[2]);
                w.h.stand(Workshop.OTHER, place[0] + 3.0, y > 0 ? w.h.world().getHeight(SITE + 3, SITE) : 120.0, place[2]);
            });
            w.h.rest(10);
        }
        w.h.rest(200);
    }

    /** The village as the host has it and as each guest sees it. */
    private void told(Workshop w) {
        BlockEntity hall = hall(w);
        if (hall == null) {
            w.h.fail("the wand founded no village");
            return;
        }
        List<Entity> people = people(w);
        w.h.note("the village " + Mods.get(hall, "name") + " at " + hall.x + " " + hall.y + " " + hall.z + " has " + people.size()
                + " villagers, " + ((java.util.Collection<?>) Mods.call(hall, "getLocations")).size() + " buildings, goal "
                + Mods.get(hall, "buildingGoal"));
        w.seen(hall.x, hall.y, hall.z);
        for (int guest : new int[] {Workshop.BUILDER, Workshop.OTHER}) {
            int near = 0;
            for (Entity one : people) {
                near += one.squaredDistanceTo(w.h.player(guest).x, w.h.player(guest).y, w.h.player(guest).z) < 30 * 30 ? 1 : 0;
            }
            long shown = java.util.Arrays.stream(w.h.act(guest, "entities").split(" ")).filter(e -> e.contains("MLEntity")).count();
            if (shown < near) {
                w.h.fail("guest " + guest + " sees " + shown + " villagers, " + near + " are within 30 blocks");
            } else {
                w.h.ok("village: guest " + guest + " sees " + shown + " villagers, " + near + " are within 30 blocks");
            }
        }
    }

    /** Whether the builder's client has her within a block or two of where the host has her. */
    private static boolean seen(Workshop w, Entity wife) {
        for (String each : w.h.act(Workshop.BUILDER, "entities").split(" ")) {
            if (each.startsWith(wife.getClass().getName() + "@")) {
                String[] at = each.substring(each.indexOf('@') + 1).split(",");
                if (Math.abs(Integer.parseInt(at[0]) + 0.5 - wife.x) < 1.5 && Math.abs(Integer.parseInt(at[1]) + 0.5 - wife.z) < 1.5) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int money(Workshop w) {
        return w.has(w.thing(DENIER)) + CHANGE * w.has(w.thing(SILVER));
    }

    /**
     * The village gets what its next building takes and builds it; the other player, near it, has each of its blocks as the
     * host has them.
     */
    private static void grow(Workshop w) {
        w.h.then(() -> {
            BlockEntity hall = hall(w);
            Object plan = hall == null ? null : Mods.call(hall, "getCurrentGoalBuildingPlan");
            if (plan == null) {
                w.h.fail("the village has no building in mind");
                return;
            }
            w.h.world().setTime(w.h.world().getTime() / 24000L * 24000L + 24000L + 1000L); // a morning
            ((java.util.Map<?, ?>) Mods.get(plan, "resCost")).forEach((thing, count) -> Mods.call(hall, "setGoods",
                    Mods.get(thing, "itemid"), Mods.get(thing, "itemmeta"), (Integer) count + 1));
        });
        w.h.until(BUILDING, () -> hall(w) == null || Mods.get(hall(w), "buildingLocationIP") != null, () -> w.h.fail(
                "the village began no building in " + BUILDING + " ticks: " + Mods.get(hall(w), "buildingGoal") + ", "
                + Mods.get(hall(w), "buildingGoalIssue") + ", projects left " + !(Boolean) Mods.get(hall(w), "noProjectsLeft")));
        w.h.then(() -> {
            BlockEntity hall = hall(w);
            Object at = hall == null ? null : Mods.get(hall, "buildingLocationIP");
            if (at == null) {
                return;
            }
            int[] box = {(Integer) Mods.get(at, "minx"), (Integer) Mods.get(at, "minz"), (Integer) Mods.get(at, "maxx"),
                (Integer) Mods.get(at, "maxz")};
            int y = ((Number) Mods.get(Mods.get(at, "pos"), "y")).intValue();
            w.h.stand(Workshop.OTHER, box[0] - 3.5, w.h.world().getHeight(box[0] - 4, box[1]) + 1, box[1] + 0.5);
            List<String> before = blocks(w, -1, box, y);
            Mods.call(hall, "rushBuilding"); // what its builder does block by block over days
            w.h.rest(100);
            w.h.then(() -> {
                List<String> built = blocks(w, -1, box, y);
                List<String> seen = blocks(w, Workshop.OTHER, box, y);
                int changed = 0;
                int wrong = 0;
                for (int i = 0; i < built.size(); i++) {
                    changed += built.get(i).equals(before.get(i)) ? 0 : 1;
                    wrong += built.get(i).equals(seen.get(i)) ? 0 : 1;
                }
                if (changed > 0 && wrong == 0) {
                    w.h.ok("village: it built " + Mods.get(at, "key") + ", " + changed + " blocks, as the other player sees them");
                } else {
                    w.h.fail("the building changed " + changed + " blocks, the other player sees " + wrong + " otherwise");
                }
            });
        });
    }

    /** The blocks of a building's ground up to its roof, as a guest has them or, for -1, the host. */
    private static List<String> blocks(Workshop w, int guest, int[] box, int y) {
        List<String> out = new ArrayList<>();
        for (int x = box[0]; x <= box[2]; x++) {
            for (int z = box[1]; z <= box[3]; z++) {
                for (int up = y - 2; up < y + 12; up++) {
                    out.add(guest < 0 ? w.h.world().getBlock(x, up, z) + ":" + w.h.world().getBlockMetadata(x, up, z)
                            : w.h.act(guest, "stands " + x + " " + up + " " + z).split(" ")[0]);
                }
            }
        }
        return out;
    }

    private static BlockEntity hall(Workshop w) {
        for (Object each : w.h.world().blockEntities) {
            if (each.getClass().getName().endsWith("MLTileEntityBuilding") && Boolean.TRUE.equals(Mods.get(each, "isTownhall"))
                    && Math.abs(((BlockEntity) each).x - SITE) < 100 && Math.abs(((BlockEntity) each).z - SITE) < 100) {
                return (BlockEntity) each;
            }
        }
        return null;
    }

    private static List<Entity> people(Workshop w) {
        List<Entity> out = new ArrayList<>();
        for (Object each : w.h.world().entities) {
            if (Mods.type("MLEntityVillager").isInstance(each) && !((Entity) each).removed) {
                out.add((Entity) each);
            }
        }
        return out;
    }

    /** The builder stands where the village sells, a wife of it comes there, and the first thing it can pay is bought. */
    private void trade(Workshop w) {
        Entity[] seller = new Entity[1];
        w.h.then(() -> {
            BlockEntity hall = hall(w);
            if (hall == null) {
                return;
            }
            Object shop = null;
            for (Object each : (java.util.Collection<?>) Mods.call(hall, "getLocations")) {
                String kind = String.valueOf(Mods.get(each, "shop"));
                shop = shop == null && !kind.equals("null") && !kind.isEmpty() ? each : shop;
            }
            for (Entity one : people(w)) {
                if (one.getClass().getName().endsWith("MLEntityWife") && Mods.call(one, "getTownHall") == hall) {
                    seller[0] = one;
                }
            }
            if (shop == null || seller[0] == null) {
                w.h.fail("the village has the shop " + shop + " and the wife " + seller[0]);
                return;
            }
            Object at = Mods.get(shop, "sellingPos") == null ? Mods.get(shop, "standingPos") : Mods.get(shop, "sellingPos");
            double x = ((Number) Mods.get(at, "x")).doubleValue();
            double y = ((Number) Mods.get(at, "y")).doubleValue();
            double z = ((Number) Mods.get(at, "z")).doubleValue();
            w.h.note("the shop " + Mods.get(shop, "shop") + " sells at " + x + " " + y + " " + z);
            w.h.stand(Workshop.BUILDER, x + 0.5, y, z + 0.5);
            w.h.stand(Workshop.OTHER, x + 1.5, y, z + 0.5);
            seller[0].setPosition(x + 0.5, y, z + 1.5);
            if (w.has(w.thing(DENIER)) < MONEY) {
                w.have(w.thing(DENIER), MONEY);
            }
            w.emptyHand(Workshop.BUILDER);
        });
        w.h.rest(2);
        w.h.until(100, () -> seller[0] == null || seen(w, seller[0]), () -> w.h.fail("the builder has the wife elsewhere than at "
                + seller[0].x + " " + seller[0].z + ": " + w.h.act(Workshop.BUILDER, "entities")));
        w.h.then(() -> {
            if (seller[0] != null) {
                w.h.act(Workshop.BUILDER, "interact " + seller[0].x + " " + (seller[0].y + 0.8) + " " + seller[0].z);
                w.h.act(Workshop.BUILDER, "declare");
            }
        });
        w.h.rest(8);
        int[] had = new int[2];
        w.h.then(() -> {
            if (seller[0] == null) {
                return;
            }
            String shown = w.h.act(Workshop.BUILDER, "why");
            if (!shown.contains("MLGuiTrade")) {
                w.h.fail("the villager opens " + shown + ", the host has " + w.h.player(Workshop.BUILDER).menu);
                return;
            }
            for (Object each : w.h.player(Workshop.BUILDER).menu.slots) {
                if (!each.getClass().getName().endsWith("TradeSlot") || !Boolean.TRUE.equals(Mods.get(each, "sellingSlot"))) {
                    continue;
                }
                Object problem = Mods.call(each, "isProblem");
                ItemStack sold = ((InventorySlot) each).getItem();
                w.h.note("sold: " + (sold == null ? "nothing" : Workshop.key(sold)) + ", problem " + problem);
                if (problem == null && sold != null && bought == null) {
                    bought = Workshop.key(sold);
                    had[0] = w.has(bought);
                    had[1] = money(w);
                    w.h.act(Workshop.BUILDER, "mouse " + (((InventorySlot) each).x + 8 - 124) + " " + (((InventorySlot) each).y + 8 - 111) + " 0");
                }
            }
        });
        w.h.rest(5);
        w.h.then(() -> {
            w.h.act(Workshop.BUILDER, "close");
            if (bought == null) {
                w.h.fail("nothing was for sale");
                return;
            }
            int more = w.has(bought) - had[0];
            int paid = had[1] - money(w);
            if (more > 0 && paid > 0) {
                w.h.ok("village: the builder bought " + more + " " + bought + " for " + paid + " denier");
            } else {
                w.h.fail("the builder has " + more + " more of " + bought + " and " + paid + " denier less");
            }
            w.same("having bought");
            bought = null;
        });
    }
}
