package lazuli.loader.adapter.stationapi.compat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The recipe plan's findings (loader/docs/RESOLVER.md, "Recipes"): each mod's removal of a recipe, and each grid
 * that recipes with different outputs match, read from each recipe's example grid ({@link RecipeGrids}). Lines,
 * sorted, go to {@code resolver-recipes.txt} and the log; their SHA-256 rides in the host's plan lines.
 */
final class RecipeConflicts {
    private static final String RECORD = "lazuli.loader.resolve.ids";
    private static final String AGREEMENT = "lazuli.loader.resolve.agreement";

    private RecipeConflicts() {
    }

    /**
     * A mod's removal of a game recipe is allowed (an explicit replacement); of another ecosystem's recipe whose
     * owner ranks above the remover, it is undone.
     */
    static List<String> removals(RecipeList list, RecipeGrids grids) {
        List<String> lines = new ArrayList<>();
        Set<Object> held = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        held.addAll(list);
        for (Object[] removal : new ArrayList<>(list.removed)) {
            String owner = (String) removal[1];
            String remover = (String) removal[2];
            if (held.contains(removal[0])) {
                continue; // put back in place: no removal
            }
            String recipe = grids.output(removal[0], null);
            if (owner.equals(RecipeOwners.GAME) && !remover.equals(RecipeOwners.GAME)) {
                lines.add("recipes.replaced-game " + recipe + ": " + remover + " removed the game's recipe -> allowed");
            } else if (!RecipeOwners.ecosystem(owner).equals(RecipeOwners.ecosystem(remover))
                    && RecipeOwners.rank(owner) < RecipeOwners.rank(remover)) {
                list.add(removal[0]);
                lines.add("recipes.removed " + recipe + ": " + remover + " removed " + owner + "'s recipe -> restored: "
                        + owner + " ranks first");
            }
        }
        return lines;
    }

    /**
     * One line per set of recipes that one grid matches with different outputs, with the plan's choice; each
     * example grid also goes to {@code readers}, which settles the list mods read.
     */
    static List<String> find(RecipeList list, RecipeGrids grids, RecipeReaders readers)
            throws ReflectiveOperationException {
        List<Object> recipes = new ArrayList<>(list);
        Map<Object, Object> examples = new HashMap<>();
        // a recipe can match a grid only through an item it holds: the candidates of a grid share one, or have no
        // example grid (a tag's ingredient) and are asked always
        Map<Integer, List<Object>> byItem = new HashMap<>();
        List<Object> always = new ArrayList<>();
        for (Object recipe : recipes) {
            Object example = grids.example(recipe);
            if (example == null) {
                always.add(recipe);
                continue;
            }
            examples.put(recipe, example);
            for (int item : grids.ids(example)) {
                byItem.computeIfAbsent(item, k -> new ArrayList<>()).add(recipe);
            }
        }
        List<String> lines = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Object recipe : recipes) {
            Object grid = examples.get(recipe);
            if (grid == null) {
                continue;
            }
            List<Object> matching = new ArrayList<>();
            Set<String> outputs = new LinkedHashSet<>();
            Set<Object> candidates = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            candidates.addAll(always);
            for (int item : grids.ids(grid)) {
                candidates.addAll(byItem.getOrDefault(item, new ArrayList<>()));
            }
            for (Object other : recipes) {
                if (candidates.contains(other) && grids.matches(other, grid)) {
                    matching.add(other);
                    outputs.add(grids.output(other, grid));
                }
            }
            Object chosen = RecipePlan.planChoice(list, matching);
            if (chosen != null) {
                readers.grid(recipe, matching, chosen, outputs.size() > 1,
                        grids.output(recipe, grid).equals(grids.output(chosen, grid)));
            }
            if (outputs.size() < 2) {
                continue;
            }
            List<String> parts = new ArrayList<>();
            for (Object other : matching) {
                parts.add(list.owner(other) + " " + grids.output(other, grid));
            }
            String line = "recipes.conflict " + String.join(" | ", parts) + " -> " + list.owner(chosen) + " "
                    + grids.output(chosen, grid) + " (" + reason(list, matching, chosen) + ")";
            if (seen.add(line)) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static String reason(RecipeList list, List<Object> matching, Object chosen) {
        if (chosen == matching.get(0)) {
            return list.owner(chosen).equals(RecipeOwners.GAME) ? "the game's recipe stays: no mod removed it"
                    : "registered first, as in its ecosystem alone";
        }
        return "a mod of " + RecipeOwners.ecosystem(list.owner(chosen)) + " ranks first";
    }

    /** Writes the lines beside the id record, logs them and adds {@code plan recipes <hash> <count>} to the plan. */
    static void write(List<String> lines) throws IOException {
        String record = System.getProperty(RECORD);
        StringBuilder text = new StringBuilder();
        lines.forEach(line -> text.append(line).append('\n'));
        if (record != null) {
            Path file = Paths.get(record).resolveSibling("resolver-recipes.txt");
            // headed by the plan it was made under, so a dry run tells a stale file (RESOLVER.md, "Schema")
            String plan = "# plan " + System.getProperty("lazuli.loader.resolve.fingerprint", "") + "\n";
            Files.write(file, (plan + text).getBytes(StandardCharsets.UTF_8));
        }
        lines.forEach(line -> System.out.println("[lazuli-loader] " + line));
        String hash = sha256(text.toString());
        System.out.println("[lazuli-loader] recipes.plan " + hash + ": " + lines.size() + " findings");
        System.setProperty(AGREEMENT, System.getProperty(AGREEMENT, "") + "plan recipes " + hash + " " + lines.size()
                + "\n");
    }

    private static String sha256(String text) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
