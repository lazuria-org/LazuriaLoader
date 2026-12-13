package lazuli.loader.adapter.bridge125.api;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;
import net.minecraft.block.Block;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.Language;

/**
 * The static 1.2.5 ModLoader API, relocated, on Beta 1.7.3. Each method does what ModLoader 1.2.5
 * did, through the Beta game's own registries: Beta has the same crafting, smelting and language
 * tables, so a recipe or a name a 1.2.5 mod adds behaves as it does in a Beta ModLoader mod. A 1.2.5
 * mod that calls a ModLoader method missing here is refused before it loads.
 */
public final class ModLoader {
    private static final Logger LOGGER = Logger.getLogger("ModLoader");

    private ModLoader() {
    }

    public static Logger getLogger() {
        return LOGGER;
    }

    public static List<BaseMod> getLoadedMods() {
        return new ArrayList<>(Mods.LOADED);
    }

    public static boolean isModLoaded(String name) {
        for (BaseMod mod : Mods.LOADED) {
            if (mod.getClass().getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    public static void registerBlock(Block block) {
        registerBlock(block, null);
    }

    /** Gives the block its block item, of the mod's class when it names one, as ModLoader 1.2.5 does. */
    public static void registerBlock(Block block, Class<?> itemType) {
        int id = block.id;
        try {
            Item.BY_ID[id] = itemType == null ? new BlockItem(id - 256)
                    : (Item) itemType.getConstructor(int.class).newInstance(id - 256);
        } catch (ReflectiveOperationException error) {
            throw new IllegalArgumentException("1.2.5 bridge: block item " + itemType.getName(), error);
        }
    }

    /** Names a block, an item or a stack in the game's language table: {@code <key>.name}. */
    public static void addName(Object instance, String name) {
        String key;
        if (instance instanceof Item) {
            key = ((Item) instance).getTranslationKey();
        } else if (instance instanceof Block) {
            key = ((Block) instance).getTranslationKey();
        } else if (instance instanceof ItemStack) {
            ItemStack stack = (ItemStack) instance;
            key = Item.BY_ID[stack.id].getTranslationKey(stack);
        } else {
            throw new IllegalArgumentException("1.2.5 bridge: cannot name " + instance);
        }
        if (key == null) {
            throw new IllegalArgumentException("1.2.5 bridge: " + instance + " has no translation key");
        }
        translations().setProperty(key + ".name", name);
    }

    public static void addRecipe(ItemStack output, Object... recipe) {
        CraftingManager.getInstance().registerShaped(output, recipe);
    }

    public static void addShapelessRecipe(ItemStack output, Object... ingredients) {
        CraftingManager.getInstance().registerShapeless(output, ingredients);
    }

    public static void addSmelting(int input, ItemStack output) {
        SmeltingManager.getInstance().register(input, output);
    }

    /** The language table: the one {@link Properties} field of the game's language class. */
    private static Properties translations() {
        Language language = Language.getInstance();
        for (Field field : Language.class.getDeclaredFields()) {
            if (field.getType() == Properties.class) {
                field.setAccessible(true);
                try {
                    return (Properties) field.get(language);
                } catch (IllegalAccessException error) {
                    throw new IllegalStateException("1.2.5 bridge: language table", error);
                }
            }
        }
        throw new IllegalStateException("1.2.5 bridge: the language class has no table");
    }
}
