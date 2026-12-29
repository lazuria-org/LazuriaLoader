package lazuria.mods.bridge125.api;

import java.util.ArrayList;
import java.util.List;
import lazuria.api.Registries;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Starts the translated 1.2.5 mods, in the order the adapter gives (archive discovery order, then
 * each archive's {@code mod_*} classes by name), and records what each one adds in the registry
 * facade: the blocks and items present after its {@code load()} that were not there before, owned
 * {@code bridge-1.2.5:<mod class>}. When several ecosystems share the game, the resolver's record
 * ({@code resolver-ids.txt}) takes these entries too, and a number another owner recorded is a named
 * conflict (docs/resolver/ids.md, "Ids").
 */
public final class Mods {
    static final List<BaseMod> LOADED = new ArrayList<>();
    /** Each loaded mod's owner in the registries. */
    private static final java.util.Map<BaseMod, String> OWNERS = new java.util.IdentityHashMap<>();
    /** The mod classes constructed so far, each one right after its constructor ({@code ModLoader.isModLoaded}). */
    static final List<Class<?>> CONSTRUCTED = new ArrayList<>();
    /** The registry facade, and the owner of what the mod being loaded registers: the one place ids are assigned. */
    static Registries registries;
    static String owner;

    private Mods() {
    }

    /** The loaded 1.2.5 mods, in load order. */
    public static List<BaseMod> loadedMods() {
        return java.util.Collections.unmodifiableList(LOADED);
    }

    /**
     * {@code mod.init}: constructs each mod in discovery order, then calls each one's {@code load()} in the order
     * Forge 1.2.5 starts them, by their {@code getPriorities()} ({@link ModOrder}): Railcraft after Forestry, whose
     * bottler recipes its creosote cans join, Thaumcraft last.
     */
    public static void load(List<String> classes, Registries registries) throws ReflectiveOperationException {
        Mods.registries = registries;
        List<BaseMod> built = new ArrayList<>();
        List<String> owners = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<String> priorities = new ArrayList<>();
        for (String name : classes) {
            owner = "bridge-1.2.5:" + name.replace('/', '.');
            Block[] blocks = Block.BY_ID.clone();
            Item[] items = Item.BY_ID.clone();
            Class<?> type = Class.forName(name.replace('/', '.'), true, Mods.class.getClassLoader());
            try {
                ModProps.setup(type);
            } catch (java.io.IOException error) {
                throw new IllegalStateException("1.2.5 bridge: the settings of " + name, error);
            }
            BaseMod mod = (BaseMod) type.getConstructor().newInstance();
            for (java.lang.reflect.Field field : type.getDeclaredFields()) {
                SidedProxy proxy = field.getAnnotation(SidedProxy.class);
                if (proxy != null && java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                    field.setAccessible(true);
                    field.set(null, Class.forName(proxy.clientSide(), true, type.getClassLoader()).newInstance());
                }
            }
            CONSTRUCTED.add(type);
            recordAdded(blocks, items);
            built.add(mod);
            owners.add(owner);
            names.add(type.getSimpleName());
            priorities.add(mod.getPriorities());
        }
        for (int index : ModOrder.of(names, priorities)) {
            owner = owners.get(index);
            Block[] blocks = Block.BY_ID.clone();
            Item[] items = Item.BY_ID.clone();
            built.get(index).load();
            LOADED.add(built.get(index));
            OWNERS.put(built.get(index), owner);
            recordAdded(blocks, items);
        }
    }

    /** Records what the mod being started added since {@code blocks} and {@code items} were the game's tables. */
    private static void recordAdded(Block[] blocks, Item[] items) {
        for (int id = 0; id < Block.BY_ID.length; id++) {
            replaced("block", id, blocks[id], Block.BY_ID[id]);
            if (Block.BY_ID[id] != null && Block.BY_ID[id] != blocks[id]) { // made anew too: Railcraft's, after Forestry
                lazuria.mods.bridge125.api.era.RandomTicks.era125(Block.BY_ID[id]);
            }
            if (Block.BY_ID[id] != null && blocks[id] == null) {
                registries.register(Registries.Kind.BLOCK, owner, Block.BY_ID[id].getClass().getName(), id,
                        Block.BY_ID[id]);
                record("block " + id, owner);
            }
        }
        for (int id = 0; id < Item.BY_ID.length; id++) { // the mod's items, its blocks' own too
            replaced("item", id, items[id], Item.BY_ID[id]);
            if (Item.BY_ID[id] != null && Item.BY_ID[id] != items[id]) {
                lazuria.mods.bridge125.api.era.ItemProbes.era125(Item.BY_ID[id]);
            }
        }
        for (int id = 0; id < Item.BY_ID.length; id++) { // with wide ids the block table reaches past the items' numbers
            if (Item.BY_ID[id] != null && items[id] == null && (id >= Block.BY_ID.length || Block.BY_ID[id] == null)) {
                registries.register(Registries.Kind.ITEM, owner, Item.BY_ID[id].getClass().getName(), id,
                        Item.BY_ID[id]);
                record("item " + id, owner);
            }
        }
    }

    /**
     * Tells of another mod's block or item the mod being started put its own over: a number its file was given by hand
     * or by another game's file. Whatever a world holds of the first is the second's from then on. A mod that makes its
     * own again, or replaces the game's, is no finding.
     */
    private static void replaced(String kind, int id, Object before, Object now) {
        String file = System.getProperty("lazuria.resolve.ids");
        if (file == null || before == null || now == null || before == now || before.getClass() == now.getClass()
                || Ids.games(kind, id) || lazuria.mods.bridge125.api.era.Vanilla.numbers().contains(id)) {
            return;
        }
        String said = "ids.replaced " + kind + " " + id + ": " + owner + "'s " + now.getClass().getName()
                + " took the place of " + before.getClass().getName();
        System.out.println("[lazuria-loader] " + said);
        try {
            finding(java.nio.file.Paths.get(file), said);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("resolver-findings: " + error, error);
        }
    }

    /** Adds a line to the launch's findings record (resolver/README.md, "Schema"), when the launch started one. */
    private static void finding(java.nio.file.Path record, String line) throws java.io.IOException {
        java.nio.file.Path findings = record.resolveSibling("resolver-findings.txt");
        if (java.nio.file.Files.isRegularFile(findings)) {
            java.nio.file.Files.write(findings, (line + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.APPEND);
        }
    }

    /**
     * Adds {@code <kind> <id> <owner>} to the resolver's record and to the lines a host sends its guests; fails
     * naming the owner already recorded on that number. Nothing without the launch's record file.
     */
    static void record(String number, String owner) {
        String file = System.getProperty("lazuria.resolve.ids");
        if (file == null) {
            return;
        }
        java.nio.file.Path record = java.nio.file.Paths.get(file);
        try {
            if (java.nio.file.Files.exists(record)) {
                for (String line : java.nio.file.Files.readAllLines(record, java.nio.charset.StandardCharsets.UTF_8)) {
                    if (line.startsWith(number + " ")) {
                        String conflict = "ids.conflict " + number + ": " + owner + " asks for the number "
                                + line.substring(number.length() + 1) + " holds";
                        finding(record, conflict);
                        throw new IllegalStateException(conflict);
                    }
                }
            }
            java.nio.file.Files.write(record, (number + " " + owner + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("resolver-ids: " + error, error);
        }
        String agreement = "lazuria.resolve.agreement";
        System.setProperty(agreement, System.getProperty(agreement, "") + "ids " + number + " " + owner + "\n");
    }

    /**
     * {@code mod.post-init}: the mods' entity renderers, then {@code modsLoaded()} of each mod, in load order. What a
     * mod adds there is recorded as what it adds as it loads: RedPower makes all its blocks and items then.
     */
    public static void loaded() {
        Callbacks.renderers();
        for (BaseMod mod : LOADED) {
            owner = OWNERS.get(mod);
            Block[] blocks = Block.BY_ID.clone();
            Item[] items = Item.BY_ID.clone();
            mod.modsLoaded();
            recordAdded(blocks, items);
        }
        lazuria.mods.bridge125.api.era.names.NameTable.fill(lazuria.mods.bridge125.api.era.ItemProbes.era125(), ModLoader.translations());
    }

    /** FML's {@code fuelLookup}: the largest burn time the loaded mods' {@code addFuel} give a stack, 0 for none. */
    public static int fuel(int id, int damage) {
        int most = 0;
        for (BaseMod mod : LOADED) {
            most = Math.max(most, mod.addFuel(id, damage));
        }
        return most;
    }
}
