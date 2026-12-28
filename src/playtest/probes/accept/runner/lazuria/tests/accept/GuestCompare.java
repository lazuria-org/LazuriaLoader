package lazuria.tests.accept;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * What a guest's client shows against the host's trace of every tick, fact by fact at each view:
 *
 * <ul>
 *   <li>blocks, the inventory, the cursor, the open menu's slots and the screen are the host's at that very tick;
 *   <li>a block entity's saved value is one the host's had in the {@link #LAG} ticks before it or the tick after
 *       (the host sends its data at least every 10 ticks, and the guest's copy ticks on by itself meanwhile), a
 *       number at most one of the host's own steps past those;
 *   <li>an entity is there with its kind and what it holds, within {@link #NEAR} blocks of a place the host's had in the
 *       {@link #LAG} ticks before: Beta's server tells of a cart's move every fifth tick, and the client takes three more
 *       to show it. Of several of one kind each is the one nearest. Its motion, age and other counters are each
 *       client's own, and no packet carries them.
 * </ul>
 *
 * A value a block entity saves as its default ({@code ""}, 0, none) equals no value: a client reads a missing key so.
 */
final class GuestCompare {
    static final int LAG = 11;
    private static final double NEAR = 0.75;
    private static final Pattern DEFAULT = Pattern.compile("\"\"|-?0[bsil]?|-?0\\.0[fd]|\\[\\]");
    private static final Pattern NUMBER = Pattern.compile("~?(-?[0-9.]+(?:E-?\\d+)?)[bsilfd]?");
    private static final Pattern PLACE = Pattern.compile("^E \\S+ Pos/\\d$");
    private static final Pattern HELD = Pattern.compile("^E \\S+ (id$|Item/|Items|.*/(id|Count|Damage)$)");
    /** Facts the guest's client cannot have, each with why. */
    private static final Map<Pattern, String> OWN = Map.of(
            Pattern.compile("^E \\S+ Items(/|$)"), "what lies in a cart: Beta's server tells it in the cart's open menu alone",
            Pattern.compile("^T \\S+ Owner$"), "Forestry's machines write their owner and never read it back",
            Pattern.compile("^T \\S+ (internal(Next)?Power|(next)?[pP]owerQuery)\\[\\d\\]$"),
            "a power pipe's flow of one tick, which its copy on the guest takes from its own neighbours",
            Pattern.compile("^T \\S+ (Machine/ProductionTime|\\S*Power/contents/storedEnergy)$"),
            "what the guest's copy of a machine works out itself between the host's data, from its own copies of the"
            + " engines; its open screen shows the host's number");
    /**
     * An item in a BuildCraft pipe the guest's copy lost at the pipe's middle: the copy built anew from the host's data
     * does not know its neighbour yet, and shows the item again with the next data, within {@link #LAG} ticks. Counted
     * and printed, not a difference: the pipe on the host carries it on. A Logistics pipe's buffer likewise: the copy
     * puts an item there by itself for some ticks.
     */
    private static final Pattern TRAVELLING = Pattern.compile("^T \\S+ travelingEntities\\b");
    private static final Pattern BUFFER = Pattern.compile("^T \\S+ buffercontents\\b");
    /**
     * How far in its pipe such an item is, which the guest's copy moves on by itself: counted with them. Which item it is,
     * and how many, compares.
     */
    private static final Pattern MOVING = Pattern.compile("^T \\S+ travelingEntities/\\d+/(x|y|z|toCenter|orientation|speed)$");
    final Map<String, String> firsts = new TreeMap<>();
    final Map<String, Integer> samples = new TreeMap<>();
    int compared;
    int late;
    /** The samples and pipes where the guest's copy had lost sight of a travelling item. */
    final TreeSet<String> lost = new TreeSet<>();

    GuestCompare(TraceHistory host, Map<Integer, Map<String, String>> guest, List<Pattern> tolerated) {
        for (Map.Entry<Integer, Map<String, String>> view : guest.entrySet()) {
            int tick = view.getKey();
            Map<String, String> truth = host.all(tick);
            Map<String, String> shown = EntityPairs.renamed(truth, view.getValue());
            TreeSet<String> keys = new TreeSet<>(truth.keySet());
            keys.addAll(shown.keySet());
            for (String key : keys) {
                String seen = shown.get(key);
                String real = truth.get(key);
                if (key.startsWith("E ") && !HELD.matcher(key).find() && !PLACE.matcher(key).find()
                        || OWN.keySet().stream().anyMatch(p -> p.matcher(key).find())
                        || tolerated.stream().anyMatch(p -> p.matcher(key).find())) {
                    continue;
                }
                compared++;
                // Beta's server tells nobody a field's moisture (its block asks for no update): both show a field
                if (Objects.equals(seen, real) || seen != null && real != null && seen.startsWith("tile.farmland:")
                        && real.startsWith("tile.farmland:")) {
                    continue;
                }
                if (key.startsWith("T ") && lately(host, key, seen, tick)
                        || PLACE.matcher(key).find() && (near(seen, real) || EntityPairs.passed(host, shown, key, tick, LAG, NEAR))) {
                    late++;
                    continue;
                }
                if (TRAVELLING.matcher(key).find() && (seen == null || seen.equals("[]")) || BUFFER.matcher(key).find()
                        || MOVING.matcher(key).find()) {
                    lost.add(tick + " " + key.split(" ")[1]);
                    continue;
                }
                firsts.putIfAbsent(key, tick + " " + key + ": the host " + real + ", the guest " + seen);
                samples.merge(key, 1, Integer::sum);
            }
        }
    }

    private static boolean lately(TraceHistory host, String key, String seen, int tick) {
        if (host.had(key, seen, tick - LAG, tick + 1)) {
            return true;
        }
        boolean none = seen == null || DEFAULT.matcher(seen).matches();
        List<String> values = new ArrayList<>();
        for (int t = tick - LAG; t <= tick + 1; t++) {
            String value = host.at(key, t);
            if (none && (value == null || DEFAULT.matcher(value).matches())) {
                return true;
            }
            values.add(value);
        }
        Double at = number(seen);
        if (at == null) {
            return false;
        }
        double least = Double.MAX_VALUE;
        double most = -Double.MAX_VALUE;
        double step = 0.0;
        Double last = null;
        for (String value : values) {
            Double number = number(value);
            if (number != null) {
                least = Math.min(least, number);
                most = Math.max(most, number);
                step = last == null ? step : Math.max(step, Math.abs(number - last));
                last = number;
            }
        }
        return last != null && at >= least - step * 1.01 && at <= most + step * 1.01;
    }

    private static boolean near(String seen, String real) {
        Double a = number(seen);
        Double b = number(real);
        return a != null && b != null && Math.abs(a - b) <= NEAR;
    }

    static Double number(String value) {
        java.util.regex.Matcher m = value == null ? null : NUMBER.matcher(value);
        return m == null || !m.matches() ? null : Double.valueOf(m.group(1));
    }
}
