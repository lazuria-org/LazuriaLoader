package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lazuli.loader.tool.worldkit.ClassOwners;

/**
 * One museum plot for every archive with nothing to place (a patch, a tweak, a library, or a mod
 * whose plot came out empty): rows of plank walls with a wall sign per archive on the street side,
 * three high, in title order, then a sign per stand-in entity (one its mod only draws through its
 * blocks, so it gets no pen) naming the plot it belongs to. A sign names the archive and what it does: the mod whose classes it
 * replaces most ({@code patches}), the game's ({@code changes game}), or neither ({@code own code}).
 */
final class Board {
    private Board() {
    }

    /** The archives for the board: every archive with classes, minus those with a plot and {@code skip}. */
    static List<String> archives(Attribution attribution, Collection<String> plotted, Collection<String> skip) {
        List<String> out = new ArrayList<>();
        for (String archive : attribution.replaced().keySet()) {
            if (!plotted.contains(archive) && !skip.contains(archive)) {
                out.add(archive);
            }
        }
        return out;
    }

    /** Builds the board into a placed lot; its depth is known from the archive count. */
    static void build(Site site, Lot lot, List<String> archives, Map<String, Map<String, Integer>> replaced,
            Map<String, String> titles, Collection<String> emptied, List<String[]> standIns) {
        site.sign(lot.x(0), lot.y(1), lot.z(0), lot.signToStreet(), Scenery.lines(lot.title));
        List<String> order = new ArrayList<>(archives);
        order.sort(Comparator.comparing((String a) -> titles.getOrDefault(a, a).toLowerCase()));
        int per = (lot.width - 2) * 3;
        int signs = order.size() + standIns.size();
        for (int i = 0; i < signs; i++) {
            int wall = i / per;
            int u = 1 + i % per % (lot.width - 2);
            int y = 3 - i % per / (lot.width - 2);
            int v = 2 + 3 * wall;
            if (i % per == 0) {
                site.fill(lot.x(1), lot.y(1), lot.z(v), lot.x(lot.width - 2), lot.y(3), lot.z(v), Site.PLANKS, 0);
            }
            String[] text;
            if (i < order.size()) {
                String a = order.get(i);
                text = lines(titles.getOrDefault(a, a), replaced.get(a), titles, emptied.contains(a));
            } else {
                String[] s = standIns.get(i - order.size());
                String[] from = Scenery.lines(s[1]);
                text = new String[] {s[0], "drawn only by", from[0], from.length > 1 ? from[1] : ""};
            }
            site.text(lot.x(u), lot.y(y), lot.z(v - 1), Site.WALL_SIGN, Showcase.wallFacing(lot), text);
        }
        lot.facts.put("board_signs", order.size());
        lot.facts.put("board_stand_ins", standIns.size());
        lot.depth = 2 + 3 * ((signs + per - 1) / per);
    }

    /** Two lines of title, then what the archive does. */
    static String[] lines(String title, Map<String, Integer> replaced, Map<String, String> titles, boolean emptied) {
        String[] name = Scenery.lines(title);
        String what = "own code";
        String target = "";
        String top = null;
        for (Map.Entry<String, Integer> e : replaced == null ? new java.util.TreeMap<String, Integer>().entrySet()
                : replaced.entrySet()) {
            if (!e.getKey().equals(ClassOwners.GAME) && (top == null || e.getValue() > replaced.get(top))) {
                top = e.getKey();
            }
        }
        if (top != null) {
            what = "patches";
            target = titles.getOrDefault(top, top);
        } else if (replaced != null && replaced.containsKey(ClassOwners.GAME)) {
            what = "changes game";
            target = replaced.get(ClassOwners.GAME) + " classes";
        }
        if (emptied) {
            what = "nothing placed";
        }
        return new String[] {name[0], name.length > 1 ? name[1] : "", what, target};
    }
}
