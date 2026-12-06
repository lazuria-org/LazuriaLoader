package lazuli.loader.core.registry;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.spi.Diagnostics;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Severity;

/**
 * Block ids above 255 on a game that stores one byte per block. A block constructed with such an
 * id gets the highest Beta id no block holds yet, the rule Forge's configuration uses for an id it
 * has to pick; the choice is kept in a sidecar file so the next start, and a world saved with it,
 * keep the same id. Ids at or below 255 are never touched: a clash there is the game's own error.
 * Fails closed when no Beta id is free, or when a block asks for an id this table gave away.
 */
public final class BlockIds {
    /** The first id above the Beta block range. */
    public static final int LIMIT = 256;

    private final Path sidecar;
    private final Diagnostics diagnostics;
    private final TreeMap<Integer, Integer> table = new TreeMap<>();
    private final Field blocks;

    /**
     * @param blockClass the game's block class; its one static array of itself is the id table
     * @param sidecar the file the chosen ids are kept in
     */
    public BlockIds(Class<?> blockClass, Path sidecar, Diagnostics diagnostics) {
        this.sidecar = sidecar;
        this.diagnostics = diagnostics;
        this.blocks = table(blockClass);
        read();
    }

    /** The id a block constructed with {@code requested} gets. */
    public synchronized int remap(int requested) {
        if (requested < LIMIT) {
            if (table.containsValue(requested)) {
                throw diagnostics.fatal("ids.block-taken", "block id " + requested,
                        "a block asks for id " + requested + ", which " + sidecar.getFileName()
                                + " gave to a block above 255; remove that line to choose again");
            }
            return requested;
        }
        Object[] current = current();
        Integer kept = table.get(requested);
        if (kept != null) {
            if (current[kept] != null) {
                throw diagnostics.fatal("ids.block-taken", "block id " + requested,
                        sidecar.getFileName() + " maps it to " + kept + ", which another block now holds");
            }
            return kept;
        }
        int chosen = choose(current, table);
        if (chosen < 0) {
            throw diagnostics.fatal("ids.block-full", "block id " + requested,
                    "every Beta block id (1-255) is taken; a block above 255 cannot be given one");
        }
        table.put(requested, chosen);
        write();
        diagnostics.report(Severity.WARNING, "ids.block-remapped", "block id " + requested,
                "given Beta id " + chosen + ", kept in " + sidecar.getFileName());
        return chosen;
    }

    /** The highest id in 1-255 that no block holds and the table has not given away, or -1. */
    static int choose(Object[] current, Map<Integer, Integer> given) {
        for (int id = Math.min(current.length, LIMIT) - 1; id > 0; id--) {
            if (current[id] == null && !given.containsValue(id)) {
                return id;
            }
        }
        return -1;
    }

    /** The table as sorted {@code requested assigned} rows. */
    public synchronized List<String> rows() {
        List<String> out = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : table.entrySet()) {
            out.add(entry.getKey() + " " + entry.getValue());
        }
        return out;
    }

    private Object[] current() {
        try {
            return (Object[]) blocks.get(null);
        } catch (IllegalAccessException error) {
            throw new LoaderException("ids.block-table", blocks.toString(), error);
        }
    }

    private static Field table(Class<?> blockClass) {
        Field found = null;
        for (Field field : blockClass.getDeclaredFields()) {
            boolean own = field.getType().isArray() && field.getType().getComponentType() == blockClass;
            if (own && Modifier.isStatic(field.getModifiers())) {
                if (found != null) {
                    throw new LoaderException("ids.block-table", blockClass.getName() + ": two static block arrays");
                }
                found = field;
            }
        }
        if (found == null) {
            throw new LoaderException("ids.block-table", blockClass.getName() + ": no static block array");
        }
        found.setAccessible(true);
        return found;
    }

    private void read() {
        if (!Files.isRegularFile(sidecar)) {
            return;
        }
        try {
            for (String line : Files.readAllLines(sidecar, StandardCharsets.UTF_8)) {
                String[] part = line.trim().split(" ");
                if (line.trim().isEmpty() || line.startsWith("#")) {
                    continue;
                }
                if (part.length != 3 || !part[0].equals("block")) {
                    throw new LoaderException("ids.sidecar", sidecar + ": unreadable line: " + line);
                }
                table.put(Integer.valueOf(part[1]), Integer.valueOf(part[2]));
            }
        } catch (IOException | NumberFormatException error) {
            throw new LoaderException("ids.sidecar", sidecar + ": " + error, error);
        }
    }

    private void write() {
        StringBuilder out = new StringBuilder("# lazuli-loader block ids: block <requested> <Beta id>\n");
        for (Map.Entry<Integer, Integer> entry : table.entrySet()) {
            out.append("block ").append(entry.getKey()).append(' ').append(entry.getValue()).append('\n');
        }
        try {
            Files.createDirectories(sidecar.toAbsolutePath().getParent());
            Files.write(sidecar, out.toString().getBytes(StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new LoaderException("ids.sidecar", sidecar + ": " + error, error);
        }
    }
}
