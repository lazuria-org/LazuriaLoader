package lazuria.tests.accept.guest.together.evening;

/** A chest with its provider pipe, two pipes and a request pipe at a second chest: the other player asks and is brought. */
final class LogisticsLeg implements Leg {
    private static final int Y = Workshop.Y;
    private static final int[] STORE = {4, Y, 18};
    private static final int[] REQUEST = {8, Y, 18};
    private static final int[] BROUGHT = {9, Y, 18};
    private static final String STONE = "4:0";
    private static final String WRENCH = "item.wrenchItem";

    @Override
    public String name() {
        return "logistics";
    }

    @Override
    public String needs() {
        return "logisticspipes.mod_LogisticsPipes";
    }

    @Override
    public void build(Workshop w) {
        w.make("item.PipeItemsRequestLogistics", 1);
        w.make("item.PipeItemsProviderLogistics", 1);
        w.make("item.PipeItemsBasicLogistics", 2);
        w.make(WRENCH, 1);
        w.make("54:0", 2);
        w.stand(6.5, 15.5);
        w.set("54:0", STORE[0], Y, STORE[2]);
        w.set("item.PipeItemsProviderLogistics", 5, Y, 18);
        w.set("item.PipeItemsBasicLogistics", 6, Y, 18);
        w.set("item.PipeItemsBasicLogistics", 7, Y, 18);
        w.set("item.PipeItemsRequestLogistics", REQUEST[0], Y, REQUEST[2]);
        w.set("54:0", BROUGHT[0], Y, BROUGHT[2]);
        w.fill(BROUGHT, 0, WRENCH, 1);
        w.h.then(() -> w.takes(Workshop.OTHER, BROUGHT, w.thing(WRENCH)));
        w.fill(STORE, 0, STONE, 32);
        w.h.rest(80);
        ask(w);
    }

    @Override
    public void again(Workshop w) {
        w.stand(6.5, 15.5);
        w.h.rest(80);
        ask(w);
    }

    private static void ask(Workshop w) {
        int[] before = {0};
        w.h.then(() -> {
            before[0] = w.holds(BROUGHT, STONE);
            w.hold(Workshop.OTHER, w.thing(WRENCH));
        });
        w.h.rest(3);
        w.h.then(() -> {
            w.h.use(Workshop.OTHER, REQUEST[0], REQUEST[1], REQUEST[2], 1);
        });
        w.h.rest(8);
        w.h.then(() -> w.h.act(Workshop.OTHER, "mouse -92 -74 0")); // the first thing the store has
        w.h.rest(23);
        w.h.then(() -> w.h.act(Workshop.OTHER, "button 7"));
        w.h.rest(2);
        w.h.then(() -> w.h.act(Workshop.OTHER, "button 0"));
        w.h.rest(4);
        w.h.then(() -> {
            w.h.act(Workshop.OTHER, "close");
        });
        w.h.until(600, () -> w.holds(BROUGHT, STONE) > before[0], () -> w.h.fail("the request pipe brought nothing of what was asked, "
                + w.holds(STORE, STONE) + " are in the store"));
        w.h.rest(60);
        w.h.then(() -> {
            int came = w.holds(BROUGHT, STONE) - before[0];
            if (came > 0) {
                w.h.ok("logistics: " + came + " cobblestones came as the other player asked");
            }
        });
    }
}
