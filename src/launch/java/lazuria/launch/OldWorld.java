package lazuria.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A saved world made with other copies of the mods than {@code [mods.prefer]} names, told once in a player's words:
 * the plan refuses each mod and each archive that leaves with it ({@code mods.same-mod-world}), and one answer settles
 * them all. The refusals themselves, with their evidence, stay in the plan's report.
 */
final class OldWorld {
    private static final String CODE = "mods.same-mod-world";
    /** The plan's field that holds what leaves with the copies given up. */
    private static final String OFF = CODE;
    private static final Pattern CHOSEN = Pattern.compile("\\[mods\\.prefer\\] \\S+ = \"([^\"]+)\" does not load");
    private static final String[][] NAMES = {{"buildcraft", "BuildCraft"}, {"ic2", "IC2"}, {"redpower", "RedPower"},
        {"equivalent-exchange", "Equivalent Exchange"}, {"iron-chests", "Iron Chests"}};

    /** The refusals this tells. */
    final List<String[]> told = new ArrayList<>();
    final String title;
    final String text;
    /** The mods of the world that need those copies, by name; empty when none has one. */
    final String needing;
    final String button;
    /** The lines that keep the copies, under their table's name. */
    final String lines;

    private OldWorld(List<String[]> told, List<String> mods, TreeSet<String> needing, Object off, String kept, String chosen) {
        this.told.addAll(told);
        List<String> names = new ArrayList<>();
        StringBuilder settle = new StringBuilder("[mods.prefer]");
        for (String mod : mods) {
            names.add(name(mod));
            settle.append('\n').append(mod).append(" = \"").append(kept).append('"');
        }
        title = "This world was made with the " + version(kept) + " versions of: " + String.join(", ", names);
        text = "Their " + version(chosen) + " versions cannot read what is built in it. Keep the " + version(kept)
                + " versions for this world, or go back and choose another world or pack.\n" + (off instanceof List
                        && !((List<?>) off).isEmpty() ? "With them, these " + (chosen.equals("other") ? "" : version(chosen)
                                + " ") + "mods stay off: " + names((List<?>) off) + ".\n" : "")
                + "This goes for every world in this game's folder.";
        this.needing = needing.isEmpty() ? "" : "Mods of this world that need them: " + String.join(", ", needing);
        button = "Keep the " + version(kept) + " versions";
        lines = settle.toString();
    }

    /** What the plan refuses for its worlds and one kind of copy settles; null when it refuses nothing such. */
    static OldWorld of(Resolve plan) {
        List<String[]> told = new ArrayList<>();
        TreeSet<String> mods = new TreeSet<>(Collections.reverseOrder());
        TreeSet<String> needing = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        String kept = null;
        String chosen = null;
        for (String[] refusal : plan.refusals) {
            Object fixes = plan.refusalFields.getOrDefault(refusal[0] + " " + refusal[1], Resolve.object()).get("fixes");
            if (!refusal[0].equals(CODE) || !(fixes instanceof List) || ((List<?>) fixes).size() != 1) {
                continue; // a world with content of two copies has no answer
            }
            String line = String.valueOf(((List<?>) fixes).get(0)).replace("[mods.prefer]\n", "");
            String copy = line.substring(line.indexOf('=') + 1).trim().replace("\"", "");
            if (kept != null && !kept.equals(copy)) {
                continue;
            }
            kept = copy;
            told.add(refusal);
            String mod = line.substring(0, line.indexOf('=')).trim();
            mods.add(mod);
            if (!mod.equals(refusal[1]) && refusal[1].indexOf('/') < 0 && !refusal[1].matches(".*\\.(jar|zip)")) {
                needing.add(name(refusal[1]));
            }
            Matcher other = CHOSEN.matcher(refusal[2]);
            if (other.find()) {
                chosen = chosen == null || chosen.equals(other.group(1)) ? other.group(1) : "other";
            }
        }
        List<String> order = new ArrayList<>();
        for (String[] known : NAMES) {
            if (mods.remove(known[0])) {
                order.add(known[0]);
            }
        }
        order.addAll(mods.descendingSet());
        return told.isEmpty() ? null : new OldWorld(told, order, needing,
                plan.refusalFields.getOrDefault(OFF, Resolve.object()).get("off"), kept, chosen == null ? "other" : chosen);
    }

    /** What stops a launch with no one to ask: the same words, and the lines that keep the copies. */
    String message() {
        return title + ". " + text.replace("\n", " ") + (needing.isEmpty() ? "" : " " + needing + ".") + " To keep them, lazuria.toml: "
                + lines.replace("\n", " ");
    }

    private static String names(List<?> mods) {
        TreeSet<String> out = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        mods.forEach(mod -> out.add(name(String.valueOf(mod))));
        return String.join(", ", out);
    }

    /**
     * Notes the mods that leave with the copies the player gives up: with the copy each refusal names kept instead,
     * the archives the same-mod rule leaves out too, by their mod classes.
     */
    static void noteOff(Path gameDir, ResolveMods mods, Map<String, List<ResolveModFiles>> groups) throws IOException {
        ResolveMods trial = new ResolveMods();
        trial.files.addAll(mods.files);
        List<String> copies = new ArrayList<>();
        boolean old = false;
        for (Map.Entry<String, List<ResolveModFiles>> group : groups.entrySet()) {
            Object fixes = mods.extra.getOrDefault(CODE + " " + group.getKey(), Resolve.object()).get("fixes");
            String fix = fixes instanceof List && ((List<?>) fixes).size() == 1 ? String.valueOf(((List<?>) fixes).get(0)) : null;
            old |= fix != null;
            for (ResolveModFiles copy : group.getValue()) {
                boolean kept = fix == null ? !mods.blocked.containsKey(copy.archive)
                        : fix.equals(ResolveSettle.toml(group.getKey(), ResolveMods.family(copy.ecosystem)));
                (kept ? trial.kept : trial.blocked).put(copy.archive, group.getKey());
                copies.add(copy.archive);
            }
        }
        if (!old) {
            return;
        }
        ResolveExtenders.blockExtenders(gameDir, trial);
        List<Object> off = new ArrayList<>();
        for (ResolveModFiles file : mods.files) {
            if (trial.blocked.containsKey(file.archive) && !mods.blocked.containsKey(file.archive)
                    && !copies.contains(file.archive) && !file.modClasses.isEmpty()) {
                off.add(file.modClasses.first().substring(file.modClasses.first().lastIndexOf('/') + 1));
            }
        }
        mods.extra.computeIfAbsent(OFF, k -> Resolve.object()).put("off", off);
    }

    private static String version(String family) {
        return family.equals("classic") ? "Beta" : family.equals("stationapi") ? "StationAPI" : family;
    }

    private static String name(String mod) {
        for (String[] known : NAMES) {
            if (known[0].equals(mod)) {
                return known[1];
            }
        }
        if (mod.startsWith("mod_")) {
            return mod.substring(4).replaceAll("(?<=[a-z0-9])(?=[A-Z])", " "); // its class's words
        }
        StringBuilder out = new StringBuilder();
        for (String word : mod.split("-")) {
            out.append(out.length() == 0 ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }
}
