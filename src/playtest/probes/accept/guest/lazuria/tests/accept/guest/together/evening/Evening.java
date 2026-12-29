package lazuria.tests.accept.guest.together.evening;

import java.util.Arrays;
import java.util.List;
import lazuria.tests.accept.guest.together.evening.RecipeBook.At;

/** The evening: the raw things there are, a first table and furnaces, then a leg for each mod. */
public final class Evening {
    /** What a player digs, cuts, picks and gets from beasts, by Beta's number; how gladly it is used. */
    private static final Object[][] RAW = {
        {"17:0", 1}, {"4:0", 1}, {"3:0", 1}, {"12:0", 1}, {"13:0", 1}, {"263:0", 1}, {"265:0", 2}, {"331:0", 1},
        {"337:0", 1}, {"318:0", 1}, {"287:0", 1}, {"295:0", 1}, {"296:0", 1}, {"338:0", 1}, {"352:0", 1}, {"6:0", 1}, {"81:0", 1},
        {"37:0", 1}, {"38:0", 1}, {"39:0", 1}, {"40:0", 1}, {"332:0", 1}, {"344:0", 2}, {"288:0", 1}, {"289:0", 2}, {"334:0", 2},
        {"341:0", 3}, {"351:4", 2}, {"351:0", 2}, {"351:3", 2}, {"266:0", 3}, {"348:0", 3}, {"87:0", 2}, {"88:0", 3}, {"49:0", 3},
        {"264:0", 8}, {"15:0", 2}, {"14:0", 4}, {"319:0", 2}, {"260:0", 5}, {"353:0", 1}, {"326:0", 2},
    };
    /** The same of the mods' ores, plants and bees, by the mods' names. */
    private static final String[] MODS = {
        "item.itemIngotCopper", "item.itemIngotTin", "item.itemHarz", "item.ingotCopper", "item.ingotTin", "item.ingotSilver",
        "item.nikolite", "item.ruby", "item.emerald", "item.sapphire", "item.apatite", "item.beeswax",
        "item.honeyDrop", "item.propolis", "item.phosphor", "item.peat", "tile.Holystone0", "item.Zanite", "tile.Icestone", "item.AmbrosiumShard",
        "tile.GravititeOre", "tile.AetherLog0",
    };
    private static final int FURNACES = 8;
    private final Hands h;
    private final Workshop w;
    private final RecipeBook book = new RecipeBook();

    public Evening(Hands h) {
        this.h = h;
        w = new Workshop(h, book);
        for (Object[] raw : RAW) {
            book.raw((String) raw[0], (Integer) raw[1]);
        }
        for (String name : MODS) {
            try {
                book.raw(Workshop.called(book, name), 2);
            } catch (IllegalStateException none) {
                h.note("no raw thing by the name " + name);
            }
        }
        book.reckon();
        h.note("the tables and machines make " + book.size() + " things, " + book.unread() + " recipes without cells to read");
    }

    public void play(boolean again, String legs) {
        List<Leg> all = Arrays.asList(new Ic2Leg(), new ChestsLeg(), new RedPowerLeg(), new BuildCraftLeg(),
                new ForestryLeg(), new LogisticsLeg(), new EquivalentLeg(),
                new RailcraftLeg(), new WolvesLeg(), new WirelessLeg(), new AetherLeg(),
                new FactoryLeg(), new TeleporterLeg(), new CreaturesLeg(), new ColonyLeg(),
                new VillageLeg(), new MillLeg(), new LiftLeg(), new ThaumLeg(),
                new BetaChestsLeg(), new BetaRedPowerLeg(), new BetaBuildCraftLeg(), new BetaEquivalentLeg(), new SafeLeg(),
                new SmallMachinesLeg(), new AllocatorLeg());
        if (again) {
            h.then(() -> w.held.compare());
        }
        w.place(At.TABLE, -3, Workshop.Y, 3);
        if (!again) {
            table();
        }
        for (int i = 0; i < FURNACES; i++) {
            if (!again) {
                if (i == 0) {
                    w.make("61:0", FURNACES);
                }
                w.set("61:0", i % 4 - 1, Workshop.Y, i < 4 ? 3 : -3);
            }
            w.place(At.FURNACE, i % 4 - 1, Workshop.Y, i < 4 ? 3 : -3);
        }
        for (Leg leg : all) {
            if (legs != null && !Arrays.asList(legs.split(",")).contains(leg.name())) {
                continue;
            }
            if (!w.there(leg.needs())) {
                h.then(() -> h.note("--- " + leg.name() + " stays out: the pack has no " + leg.needs()));
                continue;
            }
            h.then(() -> h.note("--- " + leg.name() + (again ? ", the host started again" : "")));
            h.then(w::putAway);
            if (again) {
                h.then(() -> w.bring(leg.keeps()));
                h.rest(5); // a thing of EE2's is ready after its first tick in a pack
                leg.again(w);
            } else {
                leg.build(w);
            }
            w.stand(0.5, 0.5);
            h.until(600, w::groundThere, () -> h.fail("after " + leg.name() + " the ground is not back on both clients"));
            h.then(() -> w.alike(leg.name()));
        }
        if (!again) {
            h.then(() -> w.held.write());
        }
        h.then(() -> h.ok("evening: " + w.made + " things made by hand" + (again ? " after the start" : "")));
    }

    /** The first table, in the builder's own grid: a log is four planks, four planks a table. */
    private void table() {
        h.then(() -> {
            h.stand(Workshop.BUILDER, 0.5, Workshop.Y, 0.5);
            w.have("17:0", 1);
            w.inventory(Workshop.BUILDER);
            w.put("17:0", 1, 1, 9);
            h.act(Workshop.BUILDER, "click 0 0 true");
            w.same("having made planks");
            for (int cell = 1; cell <= 4; cell++) {
                w.put("5:0", cell, 1, 9);
            }
            w.putBack(9);
            h.act(Workshop.BUILDER, "click 0 0 true");
            h.act(Workshop.BUILDER, "close");
        });
        h.rest(2);
        w.set("58:0", -3, Workshop.Y, 3);
    }
}
