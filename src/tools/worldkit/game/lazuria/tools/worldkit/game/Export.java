package lazuria.tools.worldkit.game;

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
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.SmeltingManager;
import net.minecraft.item.ItemStack;

/**
 * Writes the registry snapshot as tab-separated files: {@code blocks.tsv} (one row per block id and
 * distinct metadata value), {@code items.tsv} (per item id and distinct damage), {@code entities.tsv},
 * {@code block-entities.tsv}, {@code recipes.tsv}, {@code smelting.tsv} and {@code mods.tsv} (counts
 * per archive). The {@code mod} column is the archive file name, or {@code game}.
 */
final class Export {
    private Export() {
    }

    static void write(Catalog c, Path dir) throws IOException {
        Files.createDirectories(dir);
        Map<String, int[]> mods = new TreeMap<>();
        List<String> rows = new ArrayList<>();
        rows.add("id\tmeta\tmod\towner\tclass\tkey\titem_name\tmaterial\tblock_entity\tblock_entity_class");
        for (Catalog.BlockKind k : c.blocks) {
            count(mods, k.owner, 0, 1);
            String be = k.blockEntity == null ? "-" : c.blockEntityKey(k.blockEntity);
            for (int meta : k.metas) {
                count(mods, k.owner, 1, 1);
                rows.add(k.id + "\t" + meta + "\t" + Catalog.mod(k.owner) + "\t" + k.owner + "\t" + k.block.getClass().getName()
                        + "\t" + k.key + "\t" + (k.item < 0 ? "" : Survey.itemName(k.item, meta)) + "\t" + k.material + "\t" + be + "\t"
                        + (k.blockEntity == null ? "-" : k.blockEntity.getName()));
            }
        }
        write(dir.resolve("blocks.tsv"), rows);
        rows = new ArrayList<>();
        rows.add("id\tdamage\tmod\towner\tclass\tkey\tname\tmax_stack\tof_block");
        for (Catalog.ItemKind k : c.items) {
            if (!k.ofBlock) {
                count(mods, k.owner, 2, 1);
            }
            for (int damage : k.damages) {
                rows.add(k.id + "\t" + damage + "\t" + Catalog.mod(k.owner) + "\t" + k.owner + "\t" + k.item.getClass().getName()
                        + "\t" + k.key + "\t" + Survey.itemName(k.id, damage) + "\t" + k.item.getMaxStackSize() + "\t"
                        + k.ofBlock);
            }
        }
        write(dir.resolve("items.tsv"), rows);
        rows = new ArrayList<>();
        rows.add("id\tkey\tmod\towner\tclass\tliving");
        for (Catalog.EntityKind k : c.entities) {
            count(mods, k.owner, 3, 1);
            rows.add(k.id + "\t" + k.key + "\t" + Catalog.mod(k.owner) + "\t" + k.owner + "\t" + k.type.getName() + "\t"
                    + k.living);
        }
        write(dir.resolve("entities.tsv"), rows);
        rows = new ArrayList<>();
        rows.add("key\tmod\towner\tclass\tinventory");
        for (Catalog.BlockEntityKind k : c.blockEntities) {
            count(mods, k.owner, 4, 1);
            rows.add(k.key + "\t" + Catalog.mod(k.owner) + "\t" + k.owner + "\t" + k.type.getName() + "\t" + k.inventory);
        }
        write(dir.resolve("block-entities.tsv"), rows);
        recipes(c, dir, mods);
        rows = new ArrayList<>();
        rows.add("mod\tblock_ids\tblock_variants\titems\tentities\tblock_entities\trecipes");
        for (Map.Entry<String, int[]> e : mods.entrySet()) {
            int[] n = e.getValue();
            rows.add(e.getKey() + "\t" + n[0] + "\t" + n[1] + "\t" + n[2] + "\t" + n[3] + "\t" + n[4] + "\t" + n[5]);
        }
        write(dir.resolve("mods.tsv"), rows);
    }

    private static void recipes(Catalog c, Path dir, Map<String, int[]> mods) throws IOException {
        List<String> rows = new ArrayList<>();
        rows.add("mod\tresult\tinputs\tclass\tclass_owner\twidth");
        for (Object o : CraftingManager.getInstance().getRecipes()) {
            String result = "?";
            String owner = "unknown";
            try {
                ItemStack out = ((net.minecraft.crafting.recipe.Recipe) o).getResult();
                if (out != null) {
                    result = stack(out);
                    owner = ownerOfItem(c, out.id);
                }
            } catch (RuntimeException | LinkageError error) {
                result = "error:" + error.getClass().getSimpleName();
            }
            count(mods, owner, 5, 1);
            String cells = inputs(o);
            rows.add(Catalog.mod(owner) + "\t" + result + "\t" + cells + "\t" + o.getClass().getName() + "\t"
                    + c.attribution.ofClass(o.getClass()) + "\t" + Ingredients.width(o, cells.split(" ").length));
        }
        write(dir.resolve("recipes.tsv"), rows);
        rows = new ArrayList<>();
        rows.add("mod\tinput\tresult");
        for (Map.Entry<?, ?> e : smelting()) {
            if (!(e.getValue() instanceof ItemStack)) {
                continue;
            }
            ItemStack out = (ItemStack) e.getValue();
            String owner = ownerOfItem(c, out.id);
            count(mods, owner, 5, 1);
            Object in = e.getKey();
            rows.add(Catalog.mod(owner) + "\t" + (in instanceof ItemStack ? stack((ItemStack) in) : in) + "\t" + stack(out));
        }
        write(dir.resolve("smelting.tsv"), rows);
    }

    /**
     * The smelting table's entries, number keys in order, then any other key (a mod that keys the table
     * by stack or tag) by its text, so a key that is not comparable to a number is still listed.
     */
    private static List<Map.Entry<?, ?>> smelting() {
        List<Map.Entry<?, ?>> out = new ArrayList<>(((Map<?, ?>) SmeltingManager.getInstance().getRecipes()).entrySet());
        out.sort((a, b) -> {
            boolean an = a.getKey() instanceof Integer;
            boolean bn = b.getKey() instanceof Integer;
            if (an && bn) {
                return Integer.compare((Integer) a.getKey(), (Integer) b.getKey());
            }
            return an != bn ? (an ? -1 : 1) : String.valueOf(a.getKey()).compareTo(String.valueOf(b.getKey()));
        });
        return out;
    }

    static String ownerOfItem(Catalog c, int id) {
        for (Catalog.ItemKind k : c.items) {
            if (k.id == id) {
                return k.owner;
            }
        }
        return "unknown";
    }

    /** The ingredient stacks of a recipe, read by field type, since recipe classes differ per mod. */
    private static String inputs(Object recipe) {
        StringBuilder out = new StringBuilder();
        for (Class<?> type = recipe.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field f : type.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                try {
                    f.setAccessible(true);
                    Object v = f.get(recipe);
                    if (Ingredients.ore(v)) {
                        for (Object cell : v instanceof Object[] ? java.util.Arrays.asList((Object[]) v) : (List<?>) v) {
                            ItemStack st = Ingredients.oreCell(cell);
                            out.append(st == null ? "_" : st == Ingredients.UNREAD ? "?" : stack(st)).append(' ');
                        }
                    } else if (Ingredients.holds(v)) {
                        for (ItemStack s : Ingredients.cells(v)) {
                            out.append(s == null ? "_" : s == Ingredients.UNREAD ? "?" : stack(s)).append(' ');
                        }
                    } else if (v instanceof ItemStack[]) {
                        for (ItemStack s : (ItemStack[]) v) {
                            out.append(s == null ? "_" : stack(s)).append(' ');
                        }
                    } else if (v instanceof List) {
                        for (Object s : (List<?>) v) {
                            out.append(s instanceof ItemStack ? stack((ItemStack) s) : String.valueOf(s)).append(' ');
                        }
                    }
                } catch (ReflectiveOperationException | RuntimeException error) {
                    // a field we cannot read adds nothing
                }
            }
        }
        return out.length() == 0 ? "-" : out.toString().trim();
    }

    static String stack(ItemStack s) {
        return s.id + ":" + s.getMetadata() + "x" + s.size;
    }

    private static void count(Map<String, int[]> mods, String owner, int column, int n) {
        mods.computeIfAbsent(Catalog.mod(owner), k -> new int[6])[column] += n;
    }

    static void write(Path file, List<String> rows) throws IOException {
        Files.write(file, (String.join("\n", rows) + "\n").getBytes(StandardCharsets.UTF_8));
    }
}
