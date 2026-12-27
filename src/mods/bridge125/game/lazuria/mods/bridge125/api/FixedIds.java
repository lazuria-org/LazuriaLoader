package lazuria.mods.bridge125.api;

import java.io.File;
import lazuria.mods.bridge125.api.era.Worlds;
import lazuria.mods.bridge125.api.forge.Configuration;
import lazuria.mods.bridge125.api.forge.Property;
import net.minecraft.block.Block;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;

/**
 * A 1.2.5 item whose code asks a fixed number, not one from its configuration (BuildCraft's gates and pipe wires,
 * {@code DefaultProps.GATE_ID}), on a number another ecosystem's item holds or a 1.2.5 block still to be built was
 * promised. With several ecosystems (rule
 * {@code ids.era125-fixed}, docs/resolver/ids.md, "Ids") the item's constructor asks here first: the number stays
 * when nothing holds it, or the item's own block does (Ender Storage's ender chest), else the item gets the
 * number this file gave it at an earlier launch, else the highest free one ({@link Ids}), saved in
 * {@code config/bridge-1.2.5.cfg} as {@code <class>.<asked>} in Forge's item category. The resolver reads the file
 * as it reads Forge's, so the next launch's plan reserves the number before StationAPI numbers its own.
 */
public final class FixedIds {
    static final String FILE = "config/bridge-1.2.5.cfg";
    private static Configuration saved;

    private FixedIds() {
    }

    /** The item id (less 256, as an item's constructor takes it) for the asking class's fixed ask. */
    public static int fixedItem(int asked, String owner) {
        int number = asked + 256;
        if (!Ids.shared() || number <= 256 || number >= Item.BY_ID.length) {
            return asked;
        }
        Block block = number < Block.BY_ID.length ? Block.BY_ID[number] : null;
        if (block != null ? itsOwn(block, owner) : Item.BY_ID[number] == null && !Ids.blockToCome(number)) {
            return asked;
        }
        String key = owner.replaceAll("[^A-Za-z0-9]", ".") + "." + asked; // Forge's keys: letters, digits, dots
        synchronized (FixedIds.class) {
            Configuration file = file();
            Property given = file.itemProperties.get(key);
            if (given == null || !given.isIntValue() || Item.BY_ID[given.getInt() + 256] != null) {
                given = file.getOrCreateProperty(key, Configuration.CATEGORY_ITEM,
                        Integer.toString(Ids.highestItem(key) - 256));
                file.save();
            }
            ModLoader.getLogger().warning("1.2.5 bridge: item id " + asked + " of " + key + " is taken; it takes "
                    + given.value);
            Ids.configuredItem(given.getInt());
            Ids.moved(number, given.getInt() + 256);
            return given.getInt();
        }
    }

    /** Whether the asking class makes the block's own item: a block item, or an item of the archive the block is of. */
    static boolean itsOwn(Block block, String owner) {
        try {
            Class<?> item = Class.forName(owner.replace('/', '.'), false, FixedIds.class.getClassLoader());
            Object home = home(block.getClass());
            return BlockItem.class.isAssignableFrom(item) || home == null || home.equals(home(item))
                    || home.equals(home(Block.class));
        } catch (ClassNotFoundException unknown) {
            return true;
        }
    }

    private static Object home(Class<?> type) {
        java.security.CodeSource source = type.getProtectionDomain().getCodeSource();
        return source == null ? null : source.getLocation();
    }

    /**
     * The number a 1.2.5 game block or item built over another ecosystem's takes (rule {@code ids.era125-vanilla},
     * {@code era/Displaced}): the one this file gave its key at an earlier launch while that slot is empty, else
     * {@code next}'s, saved in the file's block or item category, which the next plan reserves.
     */
    public static int moved(String key, boolean block, java.util.function.IntSupplier next) {
        int offset = block ? 0 : 256;
        synchronized (FixedIds.class) {
            Configuration file = file();
            Property given = (block ? file.blockProperties : file.itemProperties).get(key);
            if (given != null && given.isIntValue() && empty(given.getInt() + offset, block)) {
                if (block) {
                    Ids.configuredBlock(key, given.getInt());
                } else {
                    Ids.configuredItem(given.getInt());
                }
                return given.getInt() + offset;
            }
            int number = next.getAsInt();
            Property saved = file.getOrCreateProperty(key, block ? Configuration.CATEGORY_BLOCK
                    : Configuration.CATEGORY_ITEM, Integer.toString(number - offset));
            saved.value = Integer.toString(number - offset);
            file.save();
            return number;
        }
    }

    private static boolean empty(int number, boolean block) {
        return number > 0 && number < Item.BY_ID.length && Item.BY_ID[number] == null
                && (!block || number < Block.BY_ID.length && Block.BY_ID[number] == null);
    }

    private static Configuration file() {
        if (saved == null) {
            saved = new Configuration(new File(Worlds.gameDir(ModLoader.getMinecraftInstance()), FILE));
            saved.load();
        }
        return saved;
    }
}
