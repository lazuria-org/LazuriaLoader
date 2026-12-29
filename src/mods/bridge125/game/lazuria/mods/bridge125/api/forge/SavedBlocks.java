package lazuria.mods.bridge125.api.forge;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The block numbers that mods' configurations held as the game started ({@code ids.era125-saved}). Forge gives a new mod
 * the highest number no block has yet, and a mod that loads later may have that one saved from before: IC2 put beside a
 * Railcraft already played took its number, and the game did not open any more. A first start finds none, so all is Forge's.
 */
final class SavedBlocks {
    private static final Pattern NUMBER = Pattern.compile("\\s*[A-Za-z0-9.]+\\s*=\\s*([0-9]{1,5})\\s*");
    private static final Map<File, boolean[]> READ = new ConcurrentHashMap<>();

    private SavedBlocks() {
    }

    /** Marks in {@code claimed} what the configurations beside this one held. */
    static void claim(File configuration, boolean[] claimed) {
        File root = configuration.getAbsoluteFile().getParentFile();
        while (root != null && !root.getName().equals("config")) {
            root = root.getParentFile();
        }
        if (root == null) {
            return;
        }
        boolean[] saved = READ.computeIfAbsent(root, dir -> read(dir, claimed.length));
        for (int id = 0; id < Math.min(saved.length, claimed.length); id++) {
            claimed[id] |= saved[id];
        }
    }

    private static boolean[] read(File root, int numbers) {
        boolean[] out = new boolean[numbers];
        try (Stream<Path> tree = Files.walk(root.toPath(), 4)) {
            for (Path file : tree.filter(each -> each.toString().endsWith(".cfg")).collect(Collectors.toList())) {
                blocks(Files.readAllLines(file, StandardCharsets.ISO_8859_1), out);
            }
        } catch (IOException | java.io.UncheckedIOException none) {
            // a first start has no folder yet
        }
        return out;
    }

    /** The numbers of a file's block category. */
    static void blocks(List<String> lines, boolean[] out) {
        boolean inside = false;
        for (String line : lines) {
            String text = line.trim();
            if (text.endsWith("{")) {
                inside = text.substring(0, text.length() - 1).trim().equals(Configuration.CATEGORY_BLOCK);
            } else if (text.equals("}")) {
                inside = false;
            } else if (inside) {
                Matcher number = NUMBER.matcher(text);
                if (number.matches() && Integer.parseInt(number.group(1)) < out.length) {
                    out[Integer.parseInt(number.group(1))] = true;
                }
            }
        }
    }
}
