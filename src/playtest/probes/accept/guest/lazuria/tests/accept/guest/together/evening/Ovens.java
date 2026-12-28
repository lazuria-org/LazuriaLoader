package lazuria.tests.accept.guest.together.evening;

import java.util.ArrayList;
import java.util.List;
import lazuria.tests.accept.guest.together.evening.RecipeBook.At;

/** Things made in time: furnaces with coal, a macerator, an alloy furnace. The builder fills them, waits and takes out. */
final class Ovens {
    private static final int EACH = 16;
    private static final int TICKS = 220;
    private final Workshop w;

    Ovens(Workshop w) {
        this.w = w;
    }

    /** The places of such a machine's store: its fuel (or -1) and its product; what goes in lies from 0 on. */
    private static int[] slots(At at) {
        return at == At.FURNACE ? new int[] {1, 2} : at == At.MACERATOR ? new int[] {-1, 2} : new int[] {9, 10};
    }

    void run(At at, List<int[]> places, List<int[]> cells, String thing, int times, int gives) {
        for (int done = 0; done < times;) {
            List<int[]> lit = new ArrayList<>();
            for (int[] place : places) {
                int n = Math.min(EACH, times - done);
                if (n <= 0) {
                    break;
                }
                done += n;
                lit.add(new int[] {place[0], place[1], place[2], n});
            }
            for (int[] one : lit) {
                w.h.then(() -> fill(at, one, cells, one[3]));
                w.h.rest(1);
            }
            int[] first = lit.get(0);
            w.h.rest(20);
            w.h.until(TICKS * first[3] * (at == At.MACERATOR ? 2 : 1) + 200, () -> lit.stream().allMatch(one -> w.holds(one, thing)
                    >= one[3] * gives), () -> w.h.fail(at + " did not make " + first[3] * gives + " "
                    + RecipeBook.name(Workshop.split(thing)) + " in time: " + w.holds(first, thing)));
            for (int[] one : lit) {
                w.h.then(() -> take(at, one));
                w.h.rest(1);
            }
        }
    }

    private void fill(At at, int[] place, List<int[]> cells, int times) {
        int[] slots = slots(at);
        if (slots[0] >= 0) {
            w.have(Workshop.fuel(), Workshop.coal(times));
        }
        w.open(Workshop.BUILDER, place);
        int own = w.own(Workshop.BUILDER);
        for (int i = 0; i < cells.size(); i++) {
            w.put(RecipeBook.key(cells.get(i)), w.shown(place, i), times * cells.get(i)[2], own);
            w.putBack(own);
        }
        if (slots[0] >= 0) {
            w.put(Workshop.fuel(), w.shown(place, slots[0]), Workshop.coal(times), own);
            w.putBack(own);
        }
        w.h.act(Workshop.BUILDER, "close");
    }

    private void take(At at, int[] place) {
        w.open(Workshop.BUILDER, place);
        int slot = w.shown(place, slots(at)[1]);
        w.h.act(Workshop.BUILDER, "click " + slot + " 0 false");
        w.putBack(w.own(Workshop.BUILDER));
        w.same("taking out of " + at);
        w.h.act(Workshop.BUILDER, "close");
    }
}
