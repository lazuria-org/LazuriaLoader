package lazuria.tests.accept;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which of a guest's entities is which of the host's. A trace numbers those of one kind in the order it met them
 * ({@code E entity.cart.basic#1 Pos/0}), which is not the same on both sides.
 */
final class EntityPairs {
    private EntityPairs() {
    }

    /** The guest's facts, each entity numbered as the host's of its kind that is nearest and not taken yet. */
    static Map<String, String> renamed(Map<String, String> host, Map<String, String> guest) {
        TreeSet<String> free = names(host);
        Map<String, String> as = new HashMap<>();
        for (String name : names(guest)) {
            double[] at = place(guest, name);
            String nearest = null;
            double least = Double.MAX_VALUE;
            for (String other : free) {
                double[] there = place(host, other);
                if (kind(other).equals(kind(name)) && at != null && there != null) {
                    double far = Math.pow(at[0] - there[0], 2) + Math.pow(at[1] - there[1], 2) + Math.pow(at[2] - there[2], 2);
                    if (far < least) {
                        least = far;
                        nearest = other;
                    }
                }
            }
            if (nearest != null) {
                free.remove(nearest);
                as.put(name, nearest);
            }
        }
        Map<String, String> out = new TreeMap<>();
        for (Map.Entry<String, String> fact : guest.entrySet()) {
            String[] f = fact.getKey().split(" ", 3);
            boolean entity = f.length == 3 && f[0].equals("E");
            // one with no partner keeps a number the host has not
            String name = entity ? as.getOrDefault(f[1], host.containsKey("E " + f[1] + " id") ? f[1] + "'" : f[1]) : null;
            out.put(entity ? "E " + name + " " + f[2] : fact.getKey(), fact.getValue());
        }
        return out;
    }

    /** Whether one of the host's of the entity's kind was where the guest shows it, in the {@code lag} ticks before. */
    static boolean passed(TraceHistory host, Map<String, String> guest, String key, int tick, int lag, double near) {
        String name = key.split(" ", 3)[1];
        double[] at = place(guest, name);
        for (int t = tick; at != null && t >= tick - lag; t--) {
            Map<String, String> then = host.all(t);
            for (String other : names(then)) {
                double[] there = kind(other).equals(kind(name)) ? place(then, other) : null;
                if (there != null && Math.abs(at[0] - there[0]) <= near && Math.abs(at[1] - there[1]) <= near
                        && Math.abs(at[2] - there[2]) <= near) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * A trace's facts with its items on the ground numbered by what they are: which of two the game met first is no
     * rule of it, and a log and a stone that fell together were compared crosswise.
     */
    static Map<String, String> drops(Map<String, String> facts) {
        TreeMap<String, String> order = new TreeMap<>();
        for (String name : names(facts)) {
            if (kind(name).equals("Item")) {
                order.put(facts.get("E " + name + " Item/id") + " " + facts.get("E " + name + " Item/Damage") + " "
                        + facts.get("E " + name + " Item/Count") + " " + String.format("%6s", name.substring(5)), name);
            }
        }
        if (order.size() < 2) {
            return facts;
        }
        Map<String, String> as = new HashMap<>();
        order.values().forEach(name -> as.put(name, "Item#" + as.size()));
        Map<String, String> out = new TreeMap<>();
        facts.forEach((key, value) -> {
            String[] f = key.split(" ", 3);
            out.put(f.length == 3 && f[0].equals("E") ? "E " + as.getOrDefault(f[1], f[1]) + " " + f[2] : key, value);
        });
        return out;
    }

    private static String kind(String name) {
        return name.substring(0, name.indexOf('#') < 0 ? name.length() : name.indexOf('#'));
    }

    private static TreeSet<String> names(Map<String, String> facts) {
        TreeSet<String> out = new TreeSet<>();
        for (String key : facts.keySet()) {
            String[] f = key.split(" ", 3);
            if (f.length == 3 && f[0].equals("E")) {
                out.add(f[1]);
            }
        }
        return out;
    }

    private static double[] place(Map<String, String> facts, String name) {
        List<Double> at = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            at.add(GuestCompare.number(facts.get("E " + name + " Pos/" + i)));
        }
        return at.contains(null) ? null : new double[] {at.get(0), at.get(1), at.get(2)};
    }
}
