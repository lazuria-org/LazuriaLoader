package lazuli.loader.adapter.modloader.server;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import lazuli.loader.spi.Mappings;
import lazuli.loader.spi.Registries;
import lazuli.loader.spi.Severity;
import net.minecraft.block.Block;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.menu.InventoryMenu;
import net.minecraft.inventory.menu.InventoryMenuListener;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.locale.I18n;
import net.minecraft.network.packet.OpenInventoryMenuPacket;
import net.minecraft.server.entity.mob.player.ServerPlayerEntity;
import net.minecraft.stat.Stat;
import net.minecraft.stat.achievement.AchievementStat;

/** ModLoader's content registration on the game's own registries, recorded in the registry facade. */
public final class Content {
    private Content() {
    }

    /** Gives a block its item (a {@code BlockItem} or the mod's class) unless the item slot is taken. */
    public static void block(String owner, Block block, Class<?> itemClass) {
        if (block == null) {
            throw new IllegalArgumentException("block parameter cannot be null.");
        }
        int id = block.id;
        try {
            Item item = itemClass == null ? new BlockItem(id - 256)
                    : (Item) itemClass.getConstructor(int.class).newInstance(id - 256);
            if (Block.BY_ID[id] != null && Item.BY_ID[id] == null) {
                Item.BY_ID[id] = item;
            }
        } catch (ReflectiveOperationException error) {
            throw new RuntimeException(error);
        }
        record(Registries.Kind.BLOCK, owner, block.getClass().getName(), id, block, false);
    }

    public static void entity(String owner, Class<?> type, String name, int id) {
        record(Registries.Kind.ENTITY, owner, name, id, type, true);
    }

    public static void tileEntity(String owner, Class<?> type, String name) {
        Registries registries = ServerAdapter.context().registries();
        record(Registries.Kind.TILE_ENTITY, owner, name, registries.firstFree(Registries.Kind.TILE_ENTITY, 0,
                Integer.MAX_VALUE), type, true);
    }

    /**
     * Records a registration. A taken id is an ERROR finding, and the game registration still runs:
     * ModLoader overwrote silently.
     */
    private static void record(Registries.Kind kind, String owner, String key, int id, Object handle, boolean game) {
        Registries registries = ServerAdapter.context().registries();
        if (registries.lookup(kind, id) == null) {
            registries.register(kind, owner, key, id, handle);
            return;
        }
        ServerAdapter.context().diagnostics().report(Severity.ERROR, "modloader.id-conflict", kind + " " + id,
                owner + " (" + key + ") overwrites an earlier registration");
        if (game) {
            ServerAdapter.gameRegister(kind, key, id, handle);
        }
    }

    public static void shaped(ItemStack result, Object[] pattern) {
        CraftingManager.getInstance().registerShaped(result, pattern);
    }

    public static void shapeless(ItemStack result, Object[] ingredients) {
        CraftingManager.getInstance().registerShapeless(result, ingredients);
    }

    public static void smelting(int input, ItemStack result) {
        SmeltingManager.getInstance().register(input, result);
    }

    /** Sets an achievement's name and description: from the language file for a dotted key. */
    public static void describe(AchievementStat achievement, String name, String description) {
        String key = achievement.key;
        boolean dotted = key.contains(".");
        String suffix = dotted ? key.split("\\.")[1] : null;
        PrivateFieldsSet.index(Stat.class, achievement, 1, dotted ? I18n.translate("achievement." + suffix) : name);
        PrivateFieldsSet.index(AchievementStat.class, achievement, 3,
                dotted ? I18n.translate("achievement." + suffix + ".desc") : description);
    }

    /** Opens a mod's menu for a player: next menu id, the open packet, then the menu's listener. */
    public static void openMenu(Mappings mappings, Object player, int type, Inventory inventory, InventoryMenu menu) {
        if (!(player instanceof ServerPlayerEntity)) {
            return;
        }
        ServerPlayerEntity target = (ServerPlayerEntity) player;
        try {
            String owner = mappings.unmapClass("official", ServerPlayerEntity.class.getName().replace('.', '/'));
            Method next = ServerPlayerEntity.class.getDeclaredMethod(mappings.mapMethod("official", owner, "ai", "()V"));
            next.setAccessible(true);
            next.invoke(target);
            Field menuId = PrivateFields.byName(mappings, ServerPlayerEntity.class, "bO");
            int id = menuId.getInt(target);
            target.networkHandler.sendPacket(new OpenInventoryMenuPacket(id, type, inventory.getInventoryName(),
                    inventory.getSize()));
            target.menu = menu;
            target.menu.networkId = id;
            target.menu.addListener((InventoryMenuListener) target);
        } catch (ReflectiveOperationException error) {
            throw new RuntimeException("ModLoaderMultiplayer", error);
        }
    }

    /** Writes a declared field by index. */
    private static final class PrivateFieldsSet {
        static void index(Class<?> owner, Object target, int index, Object value) {
            PrivateFields.set(PrivateFields.byIndex(owner, index), target, value);
        }
    }
}
