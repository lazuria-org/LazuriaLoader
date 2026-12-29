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
    private static final int CHARM = own(2678);
    private static final int TRADE = own(2744);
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
            learns(a, "after the host's restart one guest knows it");
            learns(b, "after the host's restart the other does");
            for (Mate mate : new Mate[] {a, b}) {
                then(mate::leave);
                rest(20);
                join(mate, mate == a ? 0.5 : 2.5, -1.5);
                learns(mate, "and once it left and came back: " + mate.name);
            }
            dead(b);
            return;
        }
        tables();
        charms();
        trades();
        mask();
        discovery();
        auras();
        nitor();
        portals();
        worlds();
        water();
        extracts();
        charm();
    }

    /** A guest sets a nitor on the ground and takes it away: its light is there for the host and both guests, and goes. */
    private void nitor() {
        then(() -> {
            empty();
            floor();
            stand(a, 0.5, -2.5);
            stand(b, 2.5, -2.5);
            new HostedGame(host, a).give(0, new int[] {own(2660), 10, 1});
            a.act("select 0");
        });
        rest(5);
        then(() -> a.act("use 0 " + (Y - 1) + " 0 1"));
        rest(40);
        then(() -> lit(14, "a nitor set by a guest"));
        then(() -> air(0, Y, 0));
        rest(40);
        then(() -> lit(0, "the nitor taken away"));
    }

    /** The light of blocks at the place and three beside it, as the host and each guest have it: one less for each step. */
    private void lit(int source, String what) {
        String own = "";
        String hosts = "";
        String[] guests = {"", ""};
        for (int x = 0; x < 4; x++) {
            own += Math.max(0, source - x) + " ";
            hosts += host.world.getLight(net.minecraft.world.LightType.BLOCK, x, Y, 0) + " ";
            guests[0] += a.act("light " + x + " " + Y + " 0") + " ";
            guests[1] += b.act("light " + x + " " + Y + " 0") + " ";
        }
        told(own.equals(hosts) && own.equals(guests[0]) && own.equals(guests[1]), what + ": light " + hosts + "on the host, " + guests[0]
                + "and " + guests[1] + "at the guests, it should be " + own);
    }

    /** One guest walks through two portals and back while the other watches: both see it arrive, and it stays there. */
    private void portals() {
        then(() -> {
            empty();
            floor();
            stand(a, -3.5, -2.5);
            stand(b, 0.5, -5.5);
            for (int x : new int[] {-4, 4}) {
                world.setBlock(x, Y, 1, 1, 0);
            }
        });
        for (int x : new int[] {-4, 4}) {
            then(() -> stand(a, x + 0.5, -2.5));
            rest(4);
            for (String item : new String[] {own(2658) + ":0", own(2659) + ":0", own(2659) + ":1", own(2659) + ":2"}) {
                then(() -> {
                    a.act("hold " + item + "*1");
                    a.player().inventory.items[a.player().inventory.selectedSlot] = new ItemStack(
                            Integer.parseInt(item.split(":")[0]), 1, Integer.parseInt(item.split(":")[1]));
                });
                rest(2);
                then(() -> a.act("use " + x + " " + Y + (item.equals(own(2658) + ":0") ? " 1 2" : " 0 1")));
                rest(2);
            }
        }
        rest(20);
        for (int from : new int[] {-4, 4}) {
            then(() -> stand(a, from + 0.5, 0.5));
            rest(60);
            then(() -> {
                int at = (int) Math.floor(a.player().x);
                String seen = b.act("entities");
                told(at == -from && a.player().health > 0 && seen.contains("player:" + a.name + "@" + -from + ","), "a guest that walks into the portal at "
                        + from + " stands at " + at + " after three seconds, its health " + a.player().health + ", and the other sees it: " + seen);
            });
        }
        then(() -> told(a.act("screen").isEmpty() && !a.gone() && !b.gone(), "both guests are still in the world"));
    }

    /** The same two seals in the Nether, which the host ticks beside its own world: neither pair takes the other for gone. */
    private void worlds() {
        net.minecraft.world.World[] nether = new net.minecraft.world.World[1];
        then(() -> {
            for (lazuria.multiplayer.game.server.Realms.Realm realm : host.realms.all()) {
                nether[0] = realm.world.dimension.id == -1 ? realm.world : nether[0];
            }
            for (int x = -8; x <= 8; x++) {
                for (int z = -4; z <= 4; z++) {
                    for (int y = Y - 1; y < Y + 4; y++) {
                        nether[0].setBlock(x, y, z, y < Y ? 1 : 0);
                    }
                }
            }
            for (int x : new int[] {-4, 4}) {
                nether[0].setBlock(x, Y, 1, 1);
                nether[0].setBlockWithMetadata(x, Y, 0, own(244), host.world.getBlockMetadata(x, Y, 0));
                net.minecraft.block.entity.BlockEntity seal = host.world.getBlockEntity(x, Y, 0);
                net.minecraft.nbt.NbtCompound runes = new net.minecraft.nbt.NbtCompound();
                seal.writeNbt(runes);
                try { // the same seal, built as the game reads one from its save
                    net.minecraft.block.entity.BlockEntity twin = seal.getClass().getConstructor().newInstance();
                    twin.readNbt(runes);
                    nether[0].setBlockEntity(x, Y, 0, twin);
                } catch (ReflectiveOperationException error) {
                    throw new IllegalStateException(error);
                }
            }
        });
        rest(60);
        then(() -> {
            told(listed().equals("-1:-4 -1:4 0:-4 0:4"), "each seal is listed under its own world: " + listed());
            net.minecraft.entity.ItemEntity diamond = new net.minecraft.entity.ItemEntity(nether[0], -3.5, Y + 0.3, 0.5,
                    new ItemStack(264, 1, 0));
            diamond.velocityX = 0;
            diamond.velocityY = 0;
            diamond.velocityZ = 0;
            nether[0].addEntity(diamond);
        });
        rest(80);
        then(() -> {
            String where = "";
            for (Object o : nether[0].entities) {
                if (o instanceof net.minecraft.entity.ItemEntity && ((net.minecraft.entity.ItemEntity) o).item.id == 264) {
                    where += (int) Math.floor(((net.minecraft.entity.ItemEntity) o).x) + " ";
                }
            }
            told(where.equals("4 "), "a diamond dropped in the Nether's portal at -4 lies at " + where);
            told(listed().equals("-1:-4 -1:4 0:-4 0:4"), "and all four seals are listed still: " + listed());
        });
    }

    /** The portals the mod lists, by dimension and x. */
    private static String listed() {
        try {
            java.lang.reflect.Field all = Kept.type(MOD).getDeclaredField("SpecialTileHM");
            java.util.List<String> out = new java.util.ArrayList<>();
            for (Object place : ((Map<?, ?>) all.get(null)).values()) {
                Class<?> type = place.getClass();
                if (type.getField("type").getByte(place) == 0) {
                    out.add(type.getField("dimension").getByte(place) + ":" + type.getField("x").getInt(place));
                }
            }
            java.util.Collections.sort(out);
            return String.join(" ", out);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final int AWAY = 240;

    /** A guest far from the other and from the host's own player puts a fire out with a wand of water. */
    private void water() {
        then(() -> {
            empty();
            stand(b, AWAY + 0.5, -1.5);
            give(b, b.player().inventory.selectedSlot, own(2745), 0, 1);
        });
        until(1200, () -> { // it stands in the air until its client has the land there
            stand(b, AWAY + 0.5, -1.5);
            if (world.block(AWAY, Y, 1) != 51) { // the host lets go what is set where no guest has loaded the land
                far();
                return false;
            }
            return b.act("loaded " + AWAY + " " + (Y - 1) + " 0").equals("true");
        }, () -> fail("the far guest's client never got the land there"));
        rest(20);
        then(() -> b.act("aim " + (AWAY + 0.5) + " " + (Y + 0.2) + " 1.5"));
        rest(3);
        then(() -> {
            told(world.block(AWAY, Y, 1) == 51, "a fire burns " + AWAY + " blocks away");
            b.act("key -99 true");
        });
        rest(60);
        then(() -> {
            b.act("key -99 false");
            told(world.block(AWAY, Y, 1) != 51, "a guest there puts it out with the wand of water: " + world.block(AWAY, Y, 1));
            stand(b, 2.5, -1.5);
        });
        rest(40);
    }

    private void far() {
        for (int x = -2; x <= 2; x++) {
            for (int z = -3; z <= 3; z++) {
                world.setBlock(AWAY + x, Y - 1, z, 1, 0);
            }
        }
        world.setBlock(AWAY, Y - 1, 1, 87, 0);
        world.setBlock(AWAY, Y, 1, 51, 0);
    }

    private static final String INFUSER = "thaumcraft.api.RecipesInfuser";
    private static final String RESEARCH = "thaumcraft.api.ThaumCraftApi";
    private static final int EXTRACT = own(2660);
    private static final int WATER_BUCKET = 326;

    /** The six extracts are infused with a bucket of water, as the game holds their recipes; the first is made. */
    private void extracts() {
        then(() -> {
            empty();
            floor();
            for (int kind = 0; kind < 6; kind++) {
                String recipe = String.valueOf(infusion(EXTRACT, 13 + kind));
                told(recipe.equals(own(2656) + ":" + kind + " " + own(2661) + ":0 " + WATER_BUCKET + ":0"), "extract " + kind
                        + " is made of " + recipe);
            }
            world.setBlock(0, Y, 0, own(242), 0);
            world.setBlock(1, Y, 0, own(243), 0);
            world.setBlock(1, Y, 1, own(244), 1);
            world.put(1, Y, 1, 2, new int[] {own(2656), 0, 1});
            world.put(1, Y, 1, 3, new int[] {own(2661), 0, 1});
            world.put(1, Y, 1, 4, new int[] {WATER_BUCKET, 0, 1});
            stand(a, 1.5, -3.5);
            world.drop(0.5, Y + 1.2, 0.5, new int[] {264, 0, 12});
        });
        until(4000, () -> made() != null, () -> { });
        then(() -> told((own(2660) + ":13").equals(made()), "an infuser makes one with the bucket: " + made()));
    }

    /** What lies in the infuser's two places for a result. */
    private String made() {
        net.minecraft.inventory.Inventory infuser = (net.minecraft.inventory.Inventory) host.world.getBlockEntity(1, Y, 1);
        for (int slot = 0; slot < 2; slot++) {
            ItemStack stack = infuser.getItem(slot);
            if (stack != null) {
                return stack.id + ":" + stack.getDamage();
            }
        }
        return null;
    }

    /** The infuser's recipe of that item, as the mod's own lists hold it; null when none makes it. */
    private static String infusion(int id, int damage) {
        try {
            Object table = Kept.type(INFUSER).getMethod("infusing").invoke(null);
            List<?> results = null;
            List<?> asked = null;
            for (java.lang.reflect.Field field : table.getClass().getDeclaredFields()) {
                field.setAccessible(true);
                Object held = java.lang.reflect.Modifier.isStatic(field.getModifiers()) ? null : field.get(table);
                if (held instanceof List && !((List<?>) held).isEmpty()) {
                    Object first = ((List<?>) held).get(0);
                    results = first instanceof ItemStack ? (List<?>) held : results;
                    asked = first instanceof ItemStack[] ? (List<?>) held : asked;
                }
            }
            for (int i = 0; i < results.size(); i++) {
                ItemStack result = (ItemStack) results.get(i);
                if (result.id == id && result.getDamage() == damage) {
                    StringBuilder out = new StringBuilder();
                    for (ItemStack stack : (ItemStack[]) asked.get(i)) {
                        out.append(out.length() == 0 ? "" : " ").append(stack.id).append(':').append(stack.getDamage());
                    }
                    return out.toString();
                }
            }
            return null;
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }

    private static final int SOULS = own(2743);

    /** With every other research known the charm of souls still cannot be come upon, and nothing makes it. */
    private void charm() {
        then(() -> {
            try {
                Class<?> api = Kept.type(RESEARCH);
                @SuppressWarnings("unchecked")
                List<Object> known = (List<Object>) api.getField("Research").get(null);
                List<Object> before = new java.util.ArrayList<>(known);
                int projects = ((List<?>) api.getField("researchProjects").get(null)).size();
                java.util.Set<Integer> souls = new java.util.TreeSet<>();
                for (int i = 0; i < projects; i++) {
                    Object[] teaches = (Object[]) ((List<?>) ((List<?>) api.getField("researchProjects").get(null)).get(i)).get(3);
                    if (teaches[0] instanceof ItemStack && ((ItemStack) teaches[0]).id == SOULS) {
                        souls.add(i);
                    }
                }
                java.util.Set<Integer> closed = new java.util.TreeSet<>();
                known.clear();
                for (int i = 0; i < projects; i++) {
                    if (!souls.contains(i)) {
                        known.add(i);
                    }
                }
                for (int i = 0; i < projects; i++) {
                    if (!(Boolean) api.getMethod("hasResearchRequisites", int.class).invoke(null, i)) {
                        closed.add(i);
                    }
                }
                known.clear();
                known.addAll(before);
                told(!souls.isEmpty() && closed.equals(souls), "of " + projects + " researches only the charm of souls stays closed: "
                        + closed + " of " + souls);
                boolean crafted = false;
                for (Object recipe : net.minecraft.crafting.CraftingManager.getInstance().getRecipes()) {
                    ItemStack result = ((net.minecraft.crafting.recipe.Recipe) recipe).getResult();
                    crafted |= result != null && result.id == SOULS;
                }
                told(!crafted && infusion(SOULS, 0) == null, "no table and no infuser makes the charm of souls");
                for (Mate mate : mates) {
                    String knows = mate.act("kept " + RESEARCH + " Research");
                    told(souls.stream().noneMatch(i -> knows.matches(".*\\b" + i + "\\b.*")), mate.name
                            + "'s book, which shows what is known, has none of it: " + knows);
                }
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(error);
            }
        });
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
                world.setBlock(4 * i, Y, 1, own(244), 4);
                world.put(4 * i, Y, 1, 0, new int[] {own(2691), i, 8});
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
            give(a, 39, own(2740), 0, 1);
            for (int[] wall : new int[][] {{0, 1}, {0, 3}, {-1, 2}, {1, 2}}) { // it would walk out of the look
                world.setBlock(wall[0], Y, wall[1], 20, 0);
                world.setBlock(wall[0], Y + 1, wall[1], 20, 0);
            }
            world.spawn("Cow", 0.5, Y, 2.5); // the host plays at peace: a foe would be gone at once
        });
        rest(4);
        then(() -> a.act("aim 0.5 " + (Y + 0.7) + " 2.5"));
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
            a.act("hold " + own(2693) + ":3*1");
            a.player().inventory.items[a.player().inventory.selectedSlot] = new ItemStack(own(2693), 1, 3);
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

    /** One that died, left dead and came back is told nothing until it lives again, and then all. */
    private void dead(Mate mate) {
        rest(80); // Beta lets nothing hurt a guest in its first 60 ticks
        then(() -> mate.player().takeDamage(null, 1000));
        rest(40);
        then(() -> told(mate.player().health <= 0, "the blow kills it: health " + mate.player().health));
        then(mate::leave);
        rest(20);
        then(() -> mate.ask("join"));
        until(1200, mate::arrived, () -> fail(mate.name + " did not come back dead"));
        rest(40);
        then(() -> {
            told(mate.player().health <= 0, "a guest that died comes back dead: health " + mate.player().health);
            mate.act("respawn");
        });
        rest(5);
        learns(mate, "and once it lives again: " + mate.name);
        then(() -> mate.player().health = 20);
    }

    /**
     * That the guest knows it, and how long its client went without: the host's word comes with the guest's first tick, and
     * a client takes none before the land under it has come.
     */
    private void learns(Mate mate, String what) {
        int[] ticks = {0};
        until(1200, () -> mate.act("kept thaumcraft.api.ThaumCraftApi Research").equals("[3]") || ticks[0]++ < 0, () -> { });
        then(() -> knows(mate, what + ", " + ticks[0] + " ticks after it came"));
    }

    private static void knows(Mate mate, String what) {
        String known = mate.act("kept thaumcraft.api.ThaumCraftApi Research");
        told(known.equals("[3]"), what + ": " + known + ", its health " + mate.player().health + " at "
                + (int) mate.player().x + " " + (int) mate.player().y + " " + (int) mate.player().z + ", its screen "
                + mate.act("screen"));
    }

    private void auras() {
        then(() -> {
            empty();
            give(a, 9, own(2666), 2, 1);
            give(a, 39, own(2667), 0, 1);
            give(b, 9, own(2666), 0, 1);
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
            // the mod counts a detector of the third kind as 3
            String gauges = a.act("kept " + MOD + " inventory 0") + a.act("kept " + MOD + " inventory 2") + " "
                    + b.act("kept " + MOD + " inventory 0") + b.act("kept " + MOD + " inventory 2");
            told(gauges.equals("31 0-1"), "each client draws the gauge its player carries: " + gauges);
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
