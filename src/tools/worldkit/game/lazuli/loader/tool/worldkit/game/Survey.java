package lazuli.loader.tool.worldkit.game;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.material.Material;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * What the registries say about each id without a world: a block's distinct metadata values (a value
 * counts when its sprites on the six faces, its dropped metadata or its item name differ from every
 * lower value's), an item's distinct damage values (by name, when the item has subtypes; a value the
 * item has no name for is not one of its items) and a
 * block's material class. Code that throws for a value only drops that value.
 */
final class Survey {
    private Survey() {
    }

    /** @param item the item that places the block, or -1 */
    static List<Integer> metas(Block block, int item) {
        List<Integer> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int meta = 0; meta < 16; meta++) {
            String signature;
            try {
                StringBuilder s = new StringBuilder();
                for (int side = 0; side < 6; side++) {
                    s.append(block.getSprite(side, meta)).append(',');
                }
                s.append(block.getDropItemMetadata(meta)).append(',').append(item < 0 ? "" : itemName(item, meta));
                signature = s.toString();
            } catch (RuntimeException | LinkageError error) {
                continue;
            }
            if (seen.add(signature)) {
                out.add(meta);
            }
        }
        return out;
    }

    /** The item's name for a damage value (damage 0 when the item has no subtypes); empty when there is no item. */
    static String itemName(int id, int damage) {
        Item item = id >= 0 && id < Item.BY_ID.length ? Item.BY_ID[id] : null;
        if (item == null) {
            return "";
        }
        try {
            return String.valueOf(item.getTranslationKey(new ItemStack(id, 1, item.hasCustomData ? damage : 0)));
        } catch (RuntimeException | LinkageError error) {
            return "";
        }
    }

    static List<Integer> damages(Item item) {
        List<Integer> out = new ArrayList<>();
        out.add(0);
        if (!item.hasCustomData) {
            return out;
        }
        Set<String> seen = new HashSet<>();
        seen.add(itemName(item.id, 0));
        for (int damage = 1; damage < 16; damage++) {
            String name = itemName(item.id, damage);
            if (!name.isEmpty() && !name.equals("null") && seen.add(name)) {
                out.add(damage);
            }
        }
        return out;
    }

    /** {@code liquid}, {@code fire}, {@code portal}, {@code explosive}, {@code plant}, {@code air} or {@code solid}. */
    static String material(Block block) {
        Material m = block.material;
        if (m == null) {
            return "solid";
        } else if (m.isLiquid()) {
            return "liquid";
        } else if (m == Material.FIRE) {
            return "fire";
        } else if (m == Material.PORTAL) {
            return "portal";
        } else if (m == Material.TNT) {
            return "explosive";
        } else if (m == Material.PLANT || m == Material.DECORATION || m == Material.SNOW_LAYER) {
            return "plant";
        } else if (m == Material.AIR) {
            return "air";
        }
        return "solid";
    }

    /** The block entity class a block makes, or {@code null}. */
    static Class<?> blockEntity(Block block) {
        if (!(block instanceof BlockWithBlockEntity)) {
            return null;
        }
        try {
            BlockEntity be = ((BlockWithBlockEntity) block).createBlockEntity();
            return be == null ? null : be.getClass();
        } catch (RuntimeException | LinkageError error) {
            return null;
        }
    }
}
