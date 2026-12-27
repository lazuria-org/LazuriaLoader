package lazuria.tests.accept.guest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.Deque;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * The numbers of a mod that picks them itself, not through Forge's configuration (RedPower writes its own
 * {@code redpower/redpower.cfg}, and stops the game when a number that file names is taken). Beside a pack it
 * so starts with no file and takes free numbers; a case still names the original's. Each block and item of the two
 * files is told to the bridge as moved ({@code Ids.moved}), so a case and its trace are translated as for any mod.
 */
public final class OwnNumbers {
    private OwnNumbers() {
    }

    /** {@code original}: the original's file ({@code accept.redpower}), or null when the case has no such mod. */
    public static void tell(String original, Path game) throws IOException {
        if (original == null) {
            return;
        }
        Path own = game.resolve("era125/redpower/redpower.cfg"); // its folder beside a classic pack's own RedPower
        own = Files.exists(own) ? own : game.resolve("redpower/redpower.cfg");
        Map<String, Integer> now = numbers(own);
        for (Map.Entry<String, Integer> asked : numbers(Paths.get(original)).entrySet()) {
            Integer given = now.get(asked.getKey());
            if (given != null && !given.equals(asked.getValue())) {
                int slot = asked.getKey().startsWith("items.") ? 256 : 0; // an item's number is 256 above its line's
                moved(asked.getValue() + slot, given + slot);
            }
        }
    }

    /**
     * The numbers whose block or item is a class of the case's own mods. Another mod of the pack may have asked one
     * of them too and moved (Thaumcraft's taint asks 250, IndustrialCraft's machines hold it): the case means its own.
     */
    static BitSet held(Path caseFile, Path game) throws IOException {
        BitSet out = new BitSet();
        for (String line : Files.readAllLines(caseFile, StandardCharsets.UTF_8)) {
            if (!line.startsWith("mods ")) {
                continue;
            }
            for (String mod : line.substring(5).trim().split(" +")) {
                Path archive = game.resolve("mods").resolve(mod);
                if (Files.exists(archive)) {
                    try (ZipFile zip = new ZipFile(archive.toFile())) {
                        held(zip, Block.BY_ID, out);
                        held(zip, Item.BY_ID, out);
                    }
                }
            }
        }
        return out;
    }

    private static void held(ZipFile zip, Object[] table, BitSet out) {
        for (int number = 0; number < table.length; number++) {
            if (table[number] != null && !(table[number] instanceof net.minecraft.item.BlockItem)) {
                String name = table[number].getClass().getName().replaceFirst("^era125\\.", "");
                if (zip.getEntry(name.replace('.', '/') + ".class") != null) {
                    out.set(number);
                }
            }
        }
    }

    /** Each {@code <group>.<name>.id} of the file: its groups are braces, one inside another. */
    private static Map<String, Integer> numbers(Path file) throws IOException {
        Map<String, Integer> out = new TreeMap<>();
        Deque<String> groups = new ArrayDeque<>();
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.endsWith("{")) {
                groups.addLast(line.substring(0, line.length() - 1).trim());
            } else if (line.equals("}")) {
                groups.removeLast();
            } else if (line.contains(".id=") || line.startsWith("id=")) {
                String key = (groups.isEmpty() ? "" : String.join(".", groups) + ".") + line.substring(0, line.indexOf('='));
                out.put(key, Integer.parseInt(line.substring(line.indexOf('=') + 1).trim()));
            }
        }
        return out;
    }

    private static void moved(int asked, int given) {
        try {
            Class.forName("lazuria.mods.bridge125.api.Ids", true, Thread.currentThread().getContextClassLoader())
                    .getMethod("moved", int.class, int.class).invoke(null, asked, given);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
        }
    }
}
