package lazuli.loader.tool.worldkit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A load-bot station plan for one lot: one bot per station, numbered from {@code firstBot}. A station's
 * role becomes the bot's work ({@code container} stations of a museum plot rotate through operate,
 * take and harvest), its waypoints come from the lot's road path, and a feeding bot is given its item
 * at login. The plan names blocks by id and position only.
 */
final class PlanText {
    private PlanText() {
    }

    static String plan(Node lot, int firstBot) {
        List<Object> stations = new ArrayList<>();
        List<Object> setup = new ArrayList<>();
        int bot = firstBot;
        for (Node s : lot.list("stations")) {
            stations.add(station(lot, s, bot, setup));
            bot++;
        }
        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("setup", setup);
        plan.put("stations", stations);
        return Json.write(plan) + "\n";
    }

    static Map<String, Object> station(Node lot, Node s, int bot, List<Object> setup) {
        Map<String, Object> st = new LinkedHashMap<>();
        st.put("name", Scenes.slug(lot.str("name", "lot")) + "-" + bot);
        st.put("pos", s.ints("pos"));
        st.put("block", s.num("block", 0));
        List<Object> bots = new ArrayList<>();
        bots.add(bot);
        st.put("bots", bots);
        st.put("work", work(s, bot, setup));
        st.put("every", s.num("every", 80));
        if (s.flag("together", false)) {
            st.put("together", true);
        }
        List<Object> via = new ArrayList<>();
        for (Node p : s.list("path")) {
            via.add(p.ints(null));
        }
        st.put("via", via);
        return st;
    }

    private static Object work(Node s, int bot, List<Object> setup) {
        String role = s.str("role", "operate");
        if (role.equals("container")) {
            role = new String[] {"operate", "take", "harvest"}[bot % 3];
        }
        Map<String, Object> w = new LinkedHashMap<>();
        Map<String, Object> args = new LinkedHashMap<>();
        switch (role) {
            case "feed":
                args.put("slot", s.num("slot", 0));
                args.put("item", s.num("item", 4));
                args.put("count", s.num("count", 4));
                setup.add("give {bot" + bot + "} " + s.num("item", 4) + " 64");
                break;
            case "take":
                args.put("slot", s.num("slot", 0));
                break;
            case "harvest":
                int[] slots = s.ints("slots");
                List<Object> list = new ArrayList<>();
                for (int i : slots == null ? new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8} : slots) {
                    list.add(i);
                }
                args.put("slots", list);
                break;
            default:
                role = "operate";
                args.put("clicks", new ArrayList<>());
                args.put("watch_ticks", s.num("watch_ticks", 40));
        }
        w.put(role, args);
        return w;
    }
}
