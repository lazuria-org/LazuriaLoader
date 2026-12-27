package lazuria.tests.accept.guest.scenario;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The trace of a case: at each sample, one line per fact, {@code <tick> <what> <where> <path>=<value>}, the same
 * on both games, so the comparator diffs the two traces sample by sample. What it records: each block of the box
 * ({@code B}, by translation key and metadata), each block entity's save data ({@code T}), each entity in the box
 * but the player ({@code E}, by type id and rank), the player's inventory ({@code I}), cursor ({@code C}), open
 * menu ({@code M}) and screen ({@code G}: a mod's screen class, else {@code game}: the game's own classes have
 * other names in each game). Where the case asks for the player ({@code P}): health, air, fire, the place of the feet to a
 * tenth of a block, and the tag of each stack carried ({@code P <slot> tag/...}).
 */
final class Recorder {
    /** What moves or ages on its own: not part of an entity's rank. */
    private static final java.util.regex.Pattern VOLATILE =
            java.util.regex.Pattern.compile("^(Pos|Motion|Rotation|Age|OnGround|FallDistance|Fire|Air|PickupDelay)\\b");
    private final Game game;
    private final int[] box;
    private final boolean player;
    private final PrintWriter out;
    private final String file;
    private int[] origin;
    private Nbt nbt;

    Recorder(Game game, int[] box, boolean player, String file) throws IOException {
        this.game = game;
        this.box = box;
        this.player = player;
        this.file = file;
        out = new PrintWriter(new OutputStreamWriter(Files.newOutputStream(Paths.get(file)), StandardCharsets.UTF_8));
    }

    void origin(int[] at) {
        origin = at;
        nbt = new Nbt(game, at);
    }

    void sample(int tick) {
        String t = tick + " ";
        for (int dx = box[0]; dx <= box[3]; dx++) {
            for (int dy = box[1]; dy <= box[4]; dy++) {
                for (int dz = box[2]; dz <= box[5]; dz++) {
                    int x = origin[0] + dx;
                    int y = origin[1] + dy;
                    int z = origin[2] + dz;
                    int id = game.block(x, y, z);
                    String where = dx + "," + dy + "," + dz;
                    if (id != 0) {
                        nbt.names.put("block " + id, game.blockName(id));
                        out.println(t + "B " + where + " =" + game.blockName(id) + ":" + game.meta(x, y, z));
                    }
                    byte[] data = game.blockEntity(x, y, z);
                    if (data != null) {
                        for (Map.Entry<String, String> leaf : nbt.flatten(data).entrySet()) {
                            out.println(t + "T " + where + " " + leaf.getKey() + "=" + leaf.getValue());
                        }
                    }
                }
            }
        }
        entities(t);
        List<int[]> inventory = game.inventory();
        for (int i = 0; i < inventory.size(); i++) {
            if (inventory.get(i) != null) {
                out.println(t + "I " + i + " =" + item(inventory.get(i)));
            }
        }
        if (player) {
            player(t);
        }
        int[] cursor = game.cursorStack();
        if (cursor != null) {
            out.println(t + "C - =" + item(cursor));
        }
        String screen = game.screen();
        out.println(t + "G - =" + (screen == null ? "none" : screen.indexOf('.') < 0 || screen.startsWith("net.minecraft.") ? "game" : screen));
        if (screen != null) {
            List<int[]> menu = game.menu();
            for (int i = 0; i < menu.size(); i++) {
                if (menu.get(i) != null) {
                    out.println(t + "M " + i + " =" + item(menu.get(i)));
                }
            }
        }
        out.flush();
    }

    /**
     * Entities by type id ({@code %20} for a space, as a case writes it), ranked within a type by what they hold,
     * then where they stand, so both games name the same one alike even where the game throws them at random.
     */
    private void entities(String t) {
        Map<String, List<Map<String, String>>> byType = new TreeMap<>();
        for (byte[] data : game.entities(origin[0] + box[0], origin[1] + box[1], origin[2] + box[2],
                origin[0] + box[3] + 1, origin[1] + box[4] + 1, origin[2] + box[5] + 1)) {
            Map<String, String> leaves = nbt.flatten(data);
            byType.computeIfAbsent(leaves.getOrDefault("id", "?"), k -> new ArrayList<>()).add(leaves);
        }
        for (Map.Entry<String, List<Map<String, String>>> type : byType.entrySet()) {
            List<Map<String, String>> list = type.getValue();
            list.sort((a, b) -> rank(a).compareTo(rank(b)));
            for (int i = 0; i < list.size(); i++) {
                for (Map.Entry<String, String> leaf : list.get(i).entrySet()) {
                    out.println(t + "E " + type.getKey().replace("\"", "").replace(" ", "%20") + "#" + i + " "
                            + leaf.getKey() + "=" + leaf.getValue());
                }
            }
        }
    }

    private void player(String t) {
        Map<String, String> saved = nbt.flatten(game.player());
        for (String fact : new String[] {"Health", "Air", "Fire"}) {
            out.println(t + "P - " + fact + "=" + saved.get(fact));
        }
        double[] feet = game.feet();
        out.println(t + "P - feet=" + String.format(java.util.Locale.ROOT, "~%.1f,%.1f,%.1f", feet[0] - origin[0],
                feet[1] - origin[1], feet[2] - origin[2]));
        for (int slot = 0; slot < 40; slot++) {
            byte[] data = game.carried(slot);
            if (data != null) {
                for (Map.Entry<String, String> leaf : nbt.flatten(data).entrySet()) {
                    if (leaf.getKey().startsWith("tag")) {
                        out.println(t + "P " + slot + " " + leaf.getKey() + "=" + leaf.getValue());
                    }
                }
            }
        }
    }

    private static String rank(Map<String, String> leaves) {
        StringBuilder held = new StringBuilder();
        for (Map.Entry<String, String> leaf : leaves.entrySet()) {
            if (!VOLATILE.matcher(leaf.getKey()).find()) {
                held.append(leaf.getKey()).append('=').append(leaf.getValue()).append(';');
            }
        }
        return held + "@" + leaves.get("Pos/0") + leaves.get("Pos/1") + leaves.get("Pos/2");
    }

    private String item(int[] stack) {
        nbt.names.put("item " + stack[0] + ":" + stack[1], game.itemName(stack[0], stack[1]));
        return game.itemName(stack[0], stack[1]) + ":" + stack[1] + "*" + stack[2];
    }

    /** {@code X}: a step that threw, by its text and the thrown class (the game's own classes by their kind). */
    void thrown(int tick, String step, Throwable error) {
        String type = error.getClass().getName();
        out.println(tick + " X " + step.replace(' ', '_') + " =" + (type.indexOf('.') < 0
                || type.startsWith("net.minecraft.") ? "game" : type));
        out.flush();
    }

    /** Closes the trace, and writes beside it ({@code .ids}) the numbers of the blocks and items it names. */
    void close() {
        out.close();
        try (PrintWriter ids = new PrintWriter(new OutputStreamWriter(Files.newOutputStream(Paths.get(file + ".ids")),
                StandardCharsets.UTF_8))) {
            for (Map.Entry<String, String> name : nbt.names.entrySet()) {
                ids.println(name.getKey() + " " + name.getValue());
            }
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
    }
}
