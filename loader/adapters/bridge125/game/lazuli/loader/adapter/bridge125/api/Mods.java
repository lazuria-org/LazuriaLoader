package lazuli.loader.adapter.bridge125.api;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.spi.Registries;
import net.minecraft.block.Block;
import net.minecraft.item.Item;

/**
 * Starts the translated 1.2.5 mods, in the order the adapter gives (archive discovery order, then
 * each archive's {@code mod_*} classes by name), and records what each one adds in the registry
 * facade: the blocks and items present after its {@code load()} that were not there before, owned
 * {@code bridge-1.2.5:<mod class>}.
 */
public final class Mods {
    static final List<BaseMod> LOADED = new ArrayList<>();

    private Mods() {
    }

    /** {@code mod.init}: constructs each mod, then calls its {@code load()}. */
    public static void load(List<String> classes, Registries registries) throws ReflectiveOperationException {
        for (String name : classes) {
            Block[] blocks = Block.BY_ID.clone();
            Item[] items = Item.BY_ID.clone();
            Class<?> type = Class.forName(name.replace('/', '.'), true, Mods.class.getClassLoader());
            BaseMod mod = (BaseMod) type.getConstructor().newInstance();
            mod.load();
            LOADED.add(mod);
            String owner = "bridge-1.2.5:" + type.getName();
            for (int id = 0; id < Block.BY_ID.length; id++) {
                if (Block.BY_ID[id] != null && blocks[id] == null) {
                    registries.register(Registries.Kind.BLOCK, owner, Block.BY_ID[id].getClass().getName(), id,
                            Block.BY_ID[id]);
                }
            }
            for (int id = Block.BY_ID.length; id < Item.BY_ID.length; id++) {
                if (Item.BY_ID[id] != null && items[id] == null) {
                    registries.register(Registries.Kind.ITEM, owner, Item.BY_ID[id].getClass().getName(), id,
                            Item.BY_ID[id]);
                }
            }
        }
    }

    /** {@code mod.post-init}: {@code modsLoaded()} of each mod, in load order. */
    public static void loaded() {
        for (BaseMod mod : LOADED) {
            mod.modsLoaded();
        }
    }
}
