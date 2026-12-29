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
 * The numbers the case's mods had in the original, and have beside a pack, matched by the names their configuration
 * files give them: Forge's and Forestry's files ({@code block} and {@code item} groups), RedPower's and EnderStorage's
 * own. A number
 * may differ from the one a mod asks (BuildCraft's tank had 165 in the original and asks another), and two mods may ask
 * one number, so what a mod asked does not tell which block a case means.
 */
public final class OwnNumbers {
    /** Each number a file of the original's gives, to the number that name has here. */
    private static final Map<Integer, Integer> NOW = new TreeMap<>();

    private OwnNumbers() {
    }

    /**
     * {@code original}: the folder of the original's configuration ({@code accept.original}), or null when the case is
     * not played beside a pack.
     */
    public static void tell(String original, Path game) throws IOException {
        if (original == null) {
            return;
        }
        Path from = Paths.get(original);
        try (java.util.stream.Stream<Path> files = Files.walk(from)) {
            for (Path asked : files.filter(f -> f.toString().matches(".*[.](cfg|conf)")).sorted().toArray(Path[]::new)) {
                String name = from.relativize(asked).toString();
                Path own = game.resolve("era125").resolve(name); // its folder beside a classic pack's own copy
                own = Files.exists(own) ? own : game.resolve(name);
                if (Files.exists(own)) {
                    tell(numbers(asked), numbers(own));
                }
            }
        }
    }

    private static void tell(Map<String, Integer> original, Map<String, Integer> now) {
        for (Map.Entry<String, Integer> asked : original.entrySet()) {
            Integer given = now.get(asked.getKey());
            if (given != null) {
                int slot = asked.getKey().startsWith("item") ? 256 : 0; // an item's number is 256 above its line's
                NOW.put(asked.getValue() + slot, given + slot);
                if (!given.equals(asked.getValue())) {
                    moved(asked.getValue() + slot, given + slot);
                }
            }
        }
    }

    /** The number here of what had {@code number} in the original, or null when no file of the original's says. */
    static Integer now(int number) {
        return NOW.get(number);
    }

    /**
     * The numbers whose block or item is a class of the case's own mods. Another mod of the pack may have asked one
     * of them too and moved: the case means its own, where no file says better ({@link #now}).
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

    /** Each {@code <group>.<name>.id} of the file, and each number of a Forge file's blocks and items. */
    private static Map<String, Integer> numbers(Path file) throws IOException {
        Map<String, Integer> out = new TreeMap<>();
        Deque<String> groups = new ArrayDeque<>();
        for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String line = raw.trim();
            if (line.endsWith("{")) {
                groups.addLast(line.substring(0, line.length() - 1).trim());
            } else if (line.equals("}")) {
                groups.removeLast();
            } else if (line.matches("[^#=]+=-?[0-9]+") && (line.contains(".id=") || line.startsWith("id=")
                    || !groups.isEmpty() && groups.getFirst().matches("block|item"))) {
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
