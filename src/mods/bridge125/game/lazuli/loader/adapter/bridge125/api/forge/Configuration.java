package lazuli.loader.adapter.bridge125.api.forge;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.util.Collection;
import java.util.Date;
import java.util.Map;
import java.util.TreeMap;
import lazuli.loader.adapter.bridge125.api.Ids;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import net.minecraft.block.Block;

/**
 * Forge 1.2.5's configuration file: categories of {@code name=value} properties in ISO-8859-1 text,
 * read and written in Forge's format so a configuration a 1.2.5 installation wrote keeps working.
 * Block ids follow Forge's rule inside Beta's range ({@link Ids}).
 */
public class Configuration {
    public static final String CATEGORY_GENERAL = "general";
    public static final String CATEGORY_BLOCK = "block";
    public static final String CATEGORY_ITEM = "item";
    private static final String LINE = "\r\n";

    public Map<String, Map<String, Property>> categories = new TreeMap<>();
    public TreeMap<String, Property> blockProperties = new TreeMap<>();
    public TreeMap<String, Property> itemProperties = new TreeMap<>();
    public TreeMap<String, Property> generalProperties = new TreeMap<>();
    private final File file;
    private boolean[] claimedBlocks;
    /** The block id property asked last, and the default it asked for. */
    private Property last;
    private int lastWanted = Integer.MIN_VALUE;

    public Configuration(File file) {
        this.file = file;
        categories.put(CATEGORY_GENERAL, generalProperties);
        categories.put(CATEGORY_BLOCK, blockProperties);
        categories.put(CATEGORY_ITEM, itemProperties);
    }

    /** A block id: the configured one, else Forge's choice of a free id, recorded in the file's block category. */
    public Property getOrCreateBlockIdProperty(String key, int wanted) {
        if (claimedBlocks == null) {
            claimedBlocks = new boolean[Block.BY_ID.length];
            for (Property configured : blockProperties.values()) {
                int id = configured.getInt(-1);
                if (id >= 0 && id < claimedBlocks.length) {
                    claimedBlocks[id] = true;
                }
            }
        }
        if (blockProperties.containsKey(key)) {
            Property configured = getOrCreateProperty(key, CATEGORY_BLOCK, Integer.toString(wanted));
            if (!configured.isIntValue()) {
                configured.value = Integer.toString(wanted);
            }
            claimedBlocks[Ids.configuredBlock(key, Integer.parseInt(configured.value))] = true;
            last = null;
            return configured;
        }
        Property chosen = new Property();
        chosen.name = key;
        int id = besideLast(wanted);
        id = id >= 0 ? id : Ids.newBlock(key, wanted, claimedBlocks);
        chosen.value = Integer.toString(id);
        claimedBlocks[id] = true;
        blockProperties.put(key, chosen);
        last = chosen;
        lastWanted = wanted;
        keep();
        return chosen;
    }

    /**
     * With several ecosystems, a new block asked next to the one asked just before (BuildCraft's still oil, then its
     * moving oil, one number below) keeps that neighbour when the default moved: the number beside the earlier one,
     * else, when the earlier one got its own default, the highest free pair, the earlier block moved there while it is
     * not made yet. An earlier one that had moved already stays: its mod may have read it. -1 otherwise.
     */
    private int besideLast(int wanted) {
        int step = wanted - lastWanted;
        int earlier = last == null ? -1 : last.getInt(-1);
        if (!Ids.shared() || earlier < 0 || step * step != 1
                || earlier == lastWanted && Ids.freeBlock(wanted, claimedBlocks)) {
            return -1;
        }
        int id = Ids.beside(earlier, step, claimedBlocks);
        if (id >= 0 || earlier != lastWanted || Block.BY_ID[earlier] != null) {
            return id;
        }
        claimedBlocks[earlier] = false;
        Ids.release(earlier);
        int pair = Ids.pair(step, claimedBlocks);
        if (pair < 0) {
            claimedBlocks[Ids.configuredBlock(last.name, earlier)] = true;
            return -1;
        }
        claimedBlocks[pair] = true;
        last.value = Integer.toString(pair);
        ModLoader.getLogger().warning("1.2.5 bridge: block ids of " + last.name + " and the next ask keep their"
                + " neighbours: " + pair + " and " + (pair + step));
        return pair + step;
    }

    /** An int property; with several ecosystems a new block or item id in it is the plan's choice ({@link Ids}). */
    public Property getOrCreateIntProperty(String key, String category, int fallback) {
        boolean ids = Ids.shared() && (CATEGORY_ITEM.equalsIgnoreCase(category)
                || CATEGORY_BLOCK.equalsIgnoreCase(category));
        Map<String, Property> source = categories.get(category.toLowerCase());
        // a block category's number is a block id: shared ids, or a default past Beta's block table (Extra Bees'
        // 4000 up), which a free Beta id takes as Forge's block id rule does
        if (CATEGORY_BLOCK.equalsIgnoreCase(category) && (ids || fallback >= Block.BY_ID.length)) {
            return getOrCreateBlockIdProperty(key, fallback);
        }
        boolean fresh = ids && (source == null || !source.containsKey(key));
        if (fresh) {
            fallback = Ids.newItem(key, fallback);
        }
        Property property = getOrCreateProperty(key, category, Integer.toString(fallback));
        if (!property.isIntValue()) {
            property.value = Integer.toString(fallback);
        }
        if (ids) {
            Ids.configuredItem(property.getInt(-1));
        }
        if (fresh) {
            keep();
        }
        return property;
    }

    /**
     * With several ecosystems, saves the file once the bridge chose a new id: a mod that never saves (BuildCraft
     * Silicon's laser) would otherwise ask again at each launch, and a guest choose apart from its host.
     */
    private void keep() {
        if (Ids.shared()) {
            save();
        }
    }

    public Property getOrCreateBooleanProperty(String key, String category, boolean fallback) {
        Property property = getOrCreateProperty(key, category, Boolean.toString(fallback));
        if (!property.isBooleanValue()) {
            property.value = Boolean.toString(fallback);
        }
        return property;
    }

    /** The property of a category (created when missing), or a new one with the value given; {@code null} without one. */
    public Property getOrCreateProperty(String key, String category, String fallback) {
        Map<String, Property> source = categories.get(category.toLowerCase());
        if (source == null) {
            source = new TreeMap<>();
            categories.put(category.toLowerCase(), source);
        }
        if (source.containsKey(key)) {
            return source.get(key);
        }
        if (fallback == null) {
            return null;
        }
        Property property = new Property();
        property.name = key;
        property.value = fallback;
        source.put(key, property);
        return property;
    }

    /** Reads the file, creating it (and its folder) when missing. */
    public void load() {
        if (file.getParentFile() != null) {
            file.getParentFile().mkdirs();
        }
        try {
            if (!file.exists() && !file.createNewFile() || !file.canRead()) {
                return;
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file),
                    "8859_1"))) {
                Map<String, Property> scope = null;
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    scope = parse(line, scope);
                }
            }
        } catch (IOException error) {
            error.printStackTrace();
        }
    }

    /** One line: a {@code name {} opens a category, {@code }} closes it, {@code name=value} sets a property. */
    private Map<String, Property> parse(String line, Map<String, Property> scope) {
        int start = -1;
        int end = -1;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '.') {
                start = start < 0 ? i : start;
                end = i;
            } else if (c == '#') {
                return scope;
            } else if (c == '{') {
                String name = line.substring(start, end + 1);
                if (!categories.containsKey(name)) {
                    categories.put(name, new TreeMap<>());
                }
                scope = categories.get(name);
            } else if (c == '}') {
                scope = null;
            } else if (c == '=') {
                String name = line.substring(start, end + 1);
                if (scope == null) {
                    throw new RuntimeException("property " + name + " has no scope");
                }
                Property property = new Property();
                property.name = name;
                property.value = line.substring(i + 1);
                scope.put(name, property);
                return scope;
            } else if (!Character.isWhitespace(c)) {
                throw new RuntimeException("unknown character " + c);
            }
        }
        return scope;
    }

    /** Writes the file in Forge's layout: a header, then each category, sorted by name. */
    public void save() {
        if (file.getParentFile() != null) {
            file.getParentFile().mkdirs();
        }
        try {
            if (!file.exists() && !file.createNewFile() || !file.canWrite()) {
                return;
            }
            try (BufferedWriter out = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file),
                    "8859_1"))) {
                out.write("# Configuration file" + LINE);
                out.write("# Generated on " + java.text.DateFormat.getInstance().format(new Date()) + LINE);
                out.write(LINE);
                for (Map.Entry<String, Map<String, Property>> category : categories.entrySet()) {
                    out.write("####################" + LINE);
                    out.write("# " + category.getKey() + " " + LINE);
                    out.write("####################" + LINE + LINE);
                    out.write(category.getKey() + " {" + LINE);
                    write(out, category.getValue().values());
                    out.write("}" + LINE + LINE);
                }
            }
        } catch (IOException error) {
            error.printStackTrace();
        }
    }

    private static void write(BufferedWriter out, Collection<Property> properties) throws IOException {
        for (Property property : properties) {
            if (property.comment != null) {
                out.write("   # " + property.comment + LINE);
            }
            out.write("   " + property.name + "=" + property.value + LINE);
        }
    }
}
