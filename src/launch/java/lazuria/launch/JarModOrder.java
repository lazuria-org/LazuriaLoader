package lazuria.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The order of the jar-mods found in {@code mods/} (docs/resolver/jar-mods.md). Two that carry different copies of
 * one class cannot both have it, so one goes over the other: as {@code [mods.over]} in {@code lazuria.toml} says,
 * else as their files show ({@link JarModClues}), else the launch is refused with the two lines that settle it.
 */
final class JarModOrder {
    static final String CODE = "mods.jar-mod-order";
    /** The jar-mods in order: a later one goes over an earlier. */
    final List<String> order = new ArrayList<>();
    /** Each decision: the mod under, the mod over, why. */
    final List<String[]> decided = new ArrayList<>();
    /** Each pair nothing settles, with the classes they want. */
    final Map<List<String>, Set<String>> open = new TreeMap<>(Comparator.comparing(Object::toString));
    private final Map<String, Set<String>> over = new TreeMap<>();
    private final JarModFinder mods;

    private JarModOrder(JarModFinder mods) {
        this.mods = mods;
    }

    /** The folder's jar-mods in order, carried to the later parts; the plan gets each decision and each question. */
    static List<String> plan(Path gameDir, Resolve plan) throws IOException {
        if (!JarMods.listed(gameDir)) {
            JarModOrder found = of(gameDir, ResolvePrefs.read(gameDir).over);
            JarMods.carry(gameDir, found.order);
            for (String[] d : found.decided) {
                Set<String> both = found.contested(d[0], d[1]);
                if (!both.isEmpty()) {
                    plan.conflicts.add(new String[] {CODE, d[0] + " " + d[1], d[0] + " " + d[1], "both change " + some(both),
                            d[1] + " goes over it: " + d[2]});
                }
            }
            found.open.forEach((pair, types) -> found.refuse(plan, pair.get(0), pair.get(1), types));
        }
        List<String> out = new ArrayList<>(JarMods.of(gameDir));
        out.removeIf(entry -> !java.nio.file.Files.isRegularFile(gameDir.resolve(entry)));
        return out;
    }

    private void refuse(Resolve plan, String a, String b, Set<String> types) {
        String subject = a + " " + b;
        plan.refusals.add(new String[] {CODE, subject, "both change " + some(types) + ", only one copy can run, and their"
                + " files do not say which was made over the other; choose in lazuria.toml: " + line(b, a) + " runs "
                + b + "'s copy; " + line(a, b) + " runs " + a + "'s"});
        Map<String, Object> extra = Resolve.object();
        extra.put("claims", subject);
        extra.put("archives", new ArrayList<Object>(Arrays.asList(a, b)));
        extra.put("classes", new ArrayList<Object>(types));
        extra.put("changes", new ArrayList<Object>(Arrays.asList(changes(a), changes(b))));
        extra.put("fixes", new ArrayList<Object>(Arrays.asList(line(b, a).replace("] ", "]\n"), line(a, b).replace("] ", "]\n"))));
        plan.refusalFields.put(CODE + " " + subject, extra);
    }

    /** How many files of the game or of another mod a jar-mod changes. */
    private int changes(String mod) {
        return (int) mods.found.get(mod).keySet().stream().filter(type -> mods.game.containsKey(type)
                || mods.found.entrySet().stream().anyMatch(o -> !o.getKey().equals(mod) && o.getValue().containsKey(type))).count();
    }

    private static String line(String over, String under) {
        return "[mods.over] \"" + over.substring("mods/".length()) + "\" = \"" + under.substring("mods/".length()) + "\"";
    }

    private static String some(Set<String> types) {
        List<String> first = new ArrayList<>(types);
        return String.join(", ", first.subList(0, Math.min(3, first.size()))) + (first.size() > 3 ? " and "
                + (first.size() - 3) + " more" : "");
    }

    /** The classes two jar-mods carry different copies of. */
    private Set<String> contested(String a, String b) {
        Set<String> out = new TreeSet<>(mods.found.get(a).keySet());
        out.removeIf(type -> !mods.found.get(b).containsKey(type) || same(type, a, b));
        return out;
    }

    static JarModOrder of(Path gameDir, Map<String, List<String>> chosen) throws IOException {
        JarModOrder out = new JarModOrder(JarModFinder.find(gameDir));
        out.decide(chosen);
        out.sort();
        out.ask();
        return out;
    }

    private void decide(Map<String, List<String>> chosen) throws IOException {
        List<String> names = new ArrayList<>(mods.found.keySet());
        for (Map.Entry<String, List<String>> line : chosen.entrySet()) {
            for (String under : line.getValue()) {
                String top = "mods/" + line.getKey();
                String low = "mods/" + under;
                if (names.contains(top) && names.contains(low)) {
                    put(low, top, "[mods.over]");
                }
            }
        }
        JarModClues clues = new JarModClues(mods);
        List<Object[]> found = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            for (int j = i + 1; j < names.size(); j++) {
                Map<JarModClues.Clue, String> a = clues.over(names.get(i), names.get(j));
                Map<JarModClues.Clue, String> b = clues.over(names.get(j), names.get(i));
                boolean loader = a.containsKey(JarModClues.Clue.BASE) || b.containsKey(JarModClues.Clue.BASE);
                if (!loader && a.containsKey(JarModClues.Clue.NEEDED) != b.containsKey(JarModClues.Clue.NEEDED)) {
                    (a.containsKey(JarModClues.Clue.NEEDED) ? b : a).clear(); // the other order would stop the game
                }
                if (patch(names.get(i)) && a.containsKey(JarModClues.Clue.PATCH)) {
                    b.remove(JarModClues.Clue.HOLDS); // a patch may take out what it does not want
                } else if (patch(names.get(j)) && b.containsKey(JarModClues.Clue.PATCH)) {
                    a.remove(JarModClues.Clue.HOLDS);
                }
                if (a.isEmpty() == b.isEmpty() && !loader) {
                    continue; // no clue, or clues for both orders
                }
                boolean first = a.containsKey(JarModClues.Clue.BASE) || b.isEmpty();
                if (!(first ? a : b).containsKey(JarModClues.Clue.BASE) && !(first ? a : b).containsKey(JarModClues.Clue.NEEDED) && patch(names.get(first ? j : i)) && !patch(names.get(first ? i : j))) {
                    continue; // its name says it was made for the other, its files that the other holds more
                }
                Map.Entry<JarModClues.Clue, String> best = (first ? a : b).entrySet().iterator().next();
                found.add(new Object[] {best.getKey(), names.get(first ? j : i), names.get(first ? i : j), best.getValue()});
            }
        }
        found.sort(Comparator.comparing(f -> (JarModClues.Clue) f[0])); // the strongest clue first; ties keep the names' order
        for (Object[] f : found) {
            JarModClues.Clue clue = (JarModClues.Clue) f[0];
            put((String) f[1], (String) f[2], (clue == JarModClues.Clue.BASE ? "the other " : "it ") + String.format(clue.text, f[3]));
        }
    }

    private static boolean patch(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).matches(".*(patch|fix|compat).*");
    }

    /** Notes that one goes over another, unless what is noted already says the opposite. */
    private void put(String under, String top, String why) {
        if (!reaches(top, under) && over.computeIfAbsent(under, k -> new TreeSet<>()).add(top)) {
            decided.add(new String[] {under, top, why});
        }
    }

    private boolean reaches(String from, String to) {
        List<String> next = new ArrayList<>(Arrays.asList(from));
        Set<String> seen = new HashSet<>();
        while (!next.isEmpty()) {
            String mod = next.remove(next.size() - 1);
            if (mod.equals(to)) {
                return true;
            }
            if (seen.add(mod)) {
                next.addAll(over.getOrDefault(mod, new TreeSet<>()));
            }
        }
        return false;
    }

    /** The loaders first, then by name, each after what it goes over. */
    private void sort() {
        JarModClues clues = new JarModClues(mods);
        List<String> left = new ArrayList<>(mods.found.keySet());
        left.sort(Comparator.<String>comparingInt(clues::base).thenComparing(Comparator.naturalOrder()));
        while (!left.isEmpty()) {
            for (String mod : left) {
                if (left.stream().noneMatch(o -> !o.equals(mod) && over.getOrDefault(o, new TreeSet<>()).contains(mod))) {
                    order.add(mod);
                    left.remove(mod);
                    break;
                }
            }
        }
    }

    /** For each class with different copies, the copies no other is known to go over: more than one is a question. */
    private void ask() {
        Map<String, List<String>> carriers = new TreeMap<>();
        order.forEach(mod -> mods.found.get(mod).keySet().forEach(
                type -> carriers.computeIfAbsent(type, k -> new ArrayList<>()).add(mod)));
        carriers.forEach((type, all) -> {
            List<String> top = new ArrayList<>();
            for (String mod : all) {
                if (all.stream().noneMatch(o -> !o.equals(mod) && !same(type, mod, o) && reaches(mod, o))) {
                    top.add(mod);
                }
            }
            for (int i = 0; i < top.size(); i++) {
                for (int j = i + 1; j < top.size(); j++) {
                    if (!same(type, top.get(i), top.get(j))) {
                        List<String> pair = new ArrayList<>(Arrays.asList(top.get(i), top.get(j)));
                        java.util.Collections.sort(pair);
                        open.computeIfAbsent(pair, k -> new TreeSet<>()).add(type);
                    }
                }
            }
        });
    }

    private boolean same(String type, String a, String b) {
        return Arrays.equals(mods.found.get(a).get(type), mods.found.get(b).get(type));
    }
}
