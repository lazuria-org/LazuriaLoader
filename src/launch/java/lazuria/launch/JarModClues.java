package lazuria.launch;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * What two jar-mods' own files say about which of them goes over the other (docs/resolver/jar-mods.md). A clue
 * speaks for one order; when clues of a pair speak for both, neither is taken and the player is asked.
 */
final class JarModClues {
    /** The clues, the strongest first. */
    enum Clue {
        BASE("is a loader other mods are made over"),
        NEEDED("has what other classes use of %s, and the other has not"),
        CARRIES("carries its own changed copy of the other, whole"),
        PATCH("only changes classes of the other"),
        HOLDS("holds what the other adds to %s, and more"),
        NAMES("names a class only the other brings, in %s");

        final String text;

        Clue(String text) {
            this.text = text;
        }
    }

    private final JarModFinder mods;
    private final Map<String, ClassNames> read = new HashMap<>();
    /** By class and member, the jar-mods' classes that use it, but the class itself. */
    private Map<String, Map<String, Set<String>>> uses;

    JarModClues(JarModFinder mods) {
        this.mods = mods;
    }

    /** The clues that {@code over} goes over {@code under}, each with the class that shows it. */
    Map<Clue, String> over(String over, String under) throws IOException {
        Map<Clue, String> out = new java.util.EnumMap<>(Clue.class);
        Map<String, byte[]> top = mods.found.get(over);
        Map<String, byte[]> low = mods.found.get(under);
        Set<String> shared = new java.util.TreeSet<>(top.keySet());
        shared.retainAll(low.keySet());
        if (shared.isEmpty()) {
            return out;
        }
        if (base(under) < base(over)) {
            out.put(Clue.BASE, "");
        }
        boolean differ = false;
        for (String type : shared) {
            if (Arrays.equals(top.get(type), low.get(type))) {
                continue;
            }
            differ |= !mods.game.containsKey(type);
            if (needed(type, names(over, type).members, names(under, type).members, low.keySet())) {
                out.putIfAbsent(Clue.NEEDED, type);
            }
            Set<String> more = added(over, type);
            Set<String> less = added(under, type);
            if (!less.isEmpty() && more.size() > less.size() && more.containsAll(less)) {
                out.putIfAbsent(Clue.HOLDS, type);
            }
            for (String name : names(over, type).classes) {
                if (low.containsKey(name) && !top.containsKey(name) && !mods.game.containsKey(name) && alone(name)) {
                    out.putIfAbsent(Clue.NAMES, type);
                }
            }
        }
        if (differ) {
            Collection<String> mine = own(top);
            Collection<String> theirs = own(low);
            if (mine.size() < theirs.size() && theirs.containsAll(mine) && !(standalone(mine) && !needs(over, mine, low))) {
                if (!standalone(mine)) {
                    out.put(Clue.PATCH, "");
                }
            } else if (theirs.size() < mine.size() && mine.containsAll(theirs) && standalone(theirs) && !needs(under, theirs, top)) {
                out.put(Clue.CARRIES, "");
            }
        }
        return out;
    }

    /**
     * Whether some class uses a member of a class that one copy declares and the other neither declares nor inherits.
     * A class the other mod replaces does not count: with that mod over this one it would be gone.
     */
    private boolean needed(String type, Set<String> has, Set<String> lacks, Set<String> replaced) throws IOException {
        if (uses == null) {
            uses = new HashMap<>();
            for (Map.Entry<String, Map<String, byte[]>> mod : mods.found.entrySet()) {
                for (String user : mod.getValue().keySet()) {
                    for (String use : names(mod.getKey(), user).uses) {
                        String owner = use.substring(0, use.indexOf('\n'));
                        if (!owner.equals(user)) {
                            uses.computeIfAbsent(owner, k -> new HashMap<>()).computeIfAbsent(use.substring(owner.length() + 1),
                                    k -> new HashSet<>()).add(user);
                        }
                    }
                }
            }
        }
        for (Map.Entry<String, Set<String>> use : uses.getOrDefault(type, new HashMap<>()).entrySet()) {
            String member = use.getKey();
            if (has.contains(member) && !lacks.contains(member) && !replaced.containsAll(use.getValue()) && !inherited(type, member)) {
                return true;
            }
        }
        return false;
    }

    /** Whether a class above declares the member; true too when one above is not known here. */
    private boolean inherited(String type, String member) throws IOException {
        byte[] file = mods.game.get(type);
        while (file != null) {
            ClassNames names = ClassNames.read(file);
            if (names.parent.equals("java/lang/Object")) {
                return false;
            }
            file = mods.above.get(names.parent);
            if (file != null && ClassNames.read(file).members.contains(member)) {
                return true;
            }
        }
        return true;
    }

    /** The loaders go under every mod: ModLoaderMP, then ModLoader, whose copies win, then Forge. */
    int base(String mod) {
        Map<String, byte[]> classes = mods.found.get(mod);
        if (classes.containsKey("forge/ForgeHooks") || classes.containsKey("forge/ForgeHooksClient")) {
            return classes.containsKey("forge/MinecraftForge") ? 3 : 4;
        }
        return classes.containsKey("ModLoader") && classes.containsKey("BaseMod") ? 2
                : classes.containsKey("ModLoaderMp") && classes.containsKey("BaseModMp") ? 1 : 4;
    }

    private Set<String> added(String mod, String type) throws IOException {
        Set<String> out = new HashSet<>(names(mod, type).all);
        if (mods.game.containsKey(type)) {
            out.removeAll(names("", type).all);
        }
        return out;
    }

    private ClassNames names(String mod, String type) throws IOException {
        String key = mod + '\n' + type;
        ClassNames known = read.get(key);
        if (known == null) {
            known = ClassNames.read(mod.isEmpty() ? mods.game.get(type) : mods.found.get(mod).get(type));
            read.put(key, known);
        }
        return known;
    }

    /** Whether at most two jar-mods bring a class: one many carry says nothing of who was made over whom. */
    private boolean alone(String type) {
        return mods.found.values().stream().filter(c -> c.containsKey(type)).count() <= 2;
    }

    private Set<String> own(Map<String, byte[]> classes) {
        Set<String> out = new HashSet<>(classes.keySet());
        out.removeAll(mods.game.keySet());
        return out;
    }

    /** Whether the classes are a mod of their own: one is its {@code mod_} class. */
    private static boolean standalone(Collection<String> classes) {
        return classes.stream().anyMatch(c -> c.startsWith("mod_") && c.indexOf('/') < 0 && c.indexOf('$') < 0);
    }

    /** Whether one of the classes names a class only the other archive has. */
    private boolean needs(String mod, Collection<String> classes, Map<String, byte[]> other) throws IOException {
        for (String type : classes) {
            for (String name : names(mod, type).classes) {
                if (other.containsKey(name) && !mods.found.get(mod).containsKey(name) && !mods.game.containsKey(name)) {
                    return true;
                }
            }
        }
        return false;
    }
}
