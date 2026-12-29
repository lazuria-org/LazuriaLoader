package lazuria.tests.accept.guest.together;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.crafting.CraftingManager;
import net.minecraft.crafting.recipe.Recipe;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/** How Many Items as its player opens it: its tabs, asked for each kind of thing the 1.2.5 mods add. */
final class RecipeList {
    private final List<Object> tabs = new ArrayList<>();
    private final Map<Integer, String> owners = new TreeMap<>();

    private RecipeList(Minecraft mc) throws ReflectiveOperationException, IOException {
        tabs.addAll((List<?>) Class.forName("mod_HowManyItems").getMethod("getTabs").invoke(null));
        String ids = System.getProperty("lazuria.resolve.ids"); // a pack of Beta's mods alone has no such file
        for (String line : ids == null || !Files.exists(java.nio.file.Paths.get(ids)) ? new ArrayList<String>() : Files.readAllLines(java.nio.file.Paths.get(ids),
                StandardCharsets.UTF_8)) {
            String[] f = line.split(" ", 3);
            owners.put(Integer.parseInt(f[1]), f[2].replaceAll(".*[:.]", ""));
        }
    }

    static String measured(Minecraft mc) {
        try {
            return new RecipeList(mc).measure();
        } catch (ReflectiveOperationException | IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private String measure() throws ReflectiveOperationException, IOException {
        Method era = owners.isEmpty() ? null : Class.forName("lazuria.mods.bridge125.api.era.ItemProbes").getMethod("isEra125",
                Item.class);
        Map<String, int[]> mods = new TreeMap<>();
        Map<String, Integer> reasons = new TreeMap<>();
        StringBuilder each = new StringBuilder("mod\tstack\tname\tmade in\tused in\twhy not\n");
        for (Object listed : (List<?>) Class.forName("hmi.Utils").getMethod("itemList").invoke(null)) {
            ItemStack stack = (ItemStack) listed;
            if (era == null || stack.getItem() == null || !(Boolean) era.invoke(null, stack.getItem())) {
                continue;
            }
            String mod = owners.getOrDefault(stack.id, "none");
            String made = shown(stack, false);
            String used = shown(stack, true);
            int[] counts = mods.computeIfAbsent(mod, any -> new int[3]);
            counts[0]++;
            counts[1] += made.isEmpty() ? 0 : 1;
            counts[2] += used.isEmpty() ? 0 : 1;
            String why = made.isEmpty() ? crafted(stack) : "";
            if (made.isEmpty()) {
                reasons.merge(mod + ": " + (why.isEmpty() ? "no recipe on the table" : why), 1, Integer::sum);
            }
            each.append(mod).append('\t').append(stack.id).append(':').append(stack.getMetadata()).append('\t').append(name(stack))
                    .append('\t').append(made).append('\t').append(used).append('\t').append(why).append('\n');
        }
        Files.write(java.nio.file.Paths.get("recipes-shown.tsv"), each.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder out = new StringBuilder("note recipes: tabs");
        for (Object tab : tabs) {
            out.append(" | ").append(tab.getClass().getSimpleName()).append(' ').append(tab.getClass().getMethod("name").invoke(tab));
        }
        mods.forEach((mod, n) -> out.append("\nnote recipes: ").append(mod).append(": of ").append(n[0]).append(" kinds ").append(n[1])
                .append(" are shown how they are made, ").append(n[2]).append(" what they are used for"));
        laid(out);
        long unread = reasons.keySet().stream().filter(why -> why.contains("a recipe of")).count();
        out.append(unread == 0 ? "\nok" : "\nFAIL").append(" recipes: each kind the table makes is shown, but for those of ").append(unread)
                .append(" kinds of recipe");
        reasons.forEach((why, n) -> out.append("\nnote recipes: not shown, ").append(why).append(": ").append(n));
        return out.toString();
    }

    /** Every recipe the crafting table's tab shows, laid on a table as shown: the game makes of it what the tab says. */
    private void laid(StringBuilder out) throws ReflectiveOperationException, IOException {
        Object tab = tabs.stream().filter(each -> each.getClass().getName().equals("hmi.tabs.TabCrafting")).findFirst().get();
        tab.getClass().getMethod("updateRecipes", ItemStack.class, Boolean.class).invoke(tab, null, false);
        int size = tab.getClass().getField("size").getInt(tab);
        int right = 0;
        int blank = 0;
        int second = 0;
        StringBuilder wrong = new StringBuilder();
        Map<String, Integer> kinds = new TreeMap<>();
        for (int i = 0; i < size; i++) {
            ItemStack[] page = ((ItemStack[][]) tab.getClass().getMethod("getItems", int.class, ItemStack.class).invoke(tab, i,
                    null))[0];
            if (page[0] == null) {
                blank++;
                continue;
            }
            net.minecraft.inventory.CraftingInventory grid = new net.minecraft.inventory.CraftingInventory(
                    new net.minecraft.inventory.menu.InventoryMenu() {
                        @Override
                        public boolean isValid(net.minecraft.entity.mob.player.PlayerEntity player) {
                            return true;
                        }
                    }, 3, 3);
            StringBuilder laid = new StringBuilder();
            for (int slot = 1; slot < page.length; slot++) {
                ItemStack each = page[slot];
                grid.setItem(slot - 1, each == null ? null : new ItemStack(each.id, 1, Math.max(0, each.getMetadata())));
                laid.append(each == null ? " -" : " " + each.id + ":" + each.getMetadata());
            }
            ItemStack made = CraftingManager.getInstance().getResult(grid);
            if (same(made, page[0])) {
                right++;
            } else if (offered(grid, page[0])) {
                second++; // two mods ask for the same things laid so, and the game takes the first
            } else {
                String owner = owners.getOrDefault(page[0].id, "the game or a Beta mod");
                kinds.merge(owner, 1, Integer::sum);
                wrong.append(owner).append('\t').append(page[0].id).append(':').append(page[0].getMetadata()).append('x').append(page[0].size)
                        .append('\t').append(name(page[0])).append('\t').append(laid).append('\t').append(made == null ? "nothing" : made.id
                        + ":" + made.getMetadata() + "x" + made.size + " " + name(made)).append('\n');
            }
        }
        Files.write(java.nio.file.Paths.get("recipes-wrong.tsv"), wrong.toString().getBytes(StandardCharsets.UTF_8));
        out.append(blank == 0 && kinds.isEmpty() && right > 0 ? "\nok" : "\nFAIL").append(" recipes: of ").append(size).append(" recipes the table's tab shows, ").append(right)
                .append(" make on a table what it says, ").append(second)
                .append(" would but for another laid the same, ").append(blank).append(" are blank, wrong are ").append(kinds);
    }

    private static boolean same(ItemStack made, ItemStack told) {
        return made != null && made.id == told.id && made.size == told.size && (made.getMetadata() == told.getMetadata()
                || !made.getItem().hasCustomData());
    }

    private static boolean offered(net.minecraft.inventory.CraftingInventory grid, ItemStack told) {
        for (Object each : CraftingManager.getInstance().getRecipes()) {
            if (((Recipe) each).matches(grid) && same(((Recipe) each).getResult(grid), told)) {
                return true;
            }
        }
        return false;
    }

    private static String name(ItemStack stack) {
        try {
            return (String) Class.forName("hmi.Utils").getMethod("getNiceItemName", ItemStack.class, boolean.class).invoke(null,
                    stack, false);
        } catch (ReflectiveOperationException error) {
            return "?";
        }
    }

    /** The tabs that show a page with something on it for the stack, as the viewer asks them. */
    private String shown(ItemStack stack, boolean uses) throws ReflectiveOperationException {
        StringBuilder out = new StringBuilder();
        for (Object tab : tabs) {
            tab.getClass().getMethod("updateRecipes", ItemStack.class, Boolean.class).invoke(tab, stack, uses);
            int size = tab.getClass().getField("size").getInt(tab);
            int full = 0;
            for (int i = 0; i < size; i++) {
                ItemStack[][] page = (ItemStack[][]) tab.getClass().getMethod("getItems", int.class, ItemStack.class).invoke(tab, i,
                        stack);
                boolean result = page[0][0] != null;
                boolean input = false;
                for (int slot = 1; slot < page[0].length; slot++) {
                    input |= page[0][slot] != null;
                }
                full += result && input ? 1 : 0;
            }
            if (full > 0) {
                out.append(out.length() == 0 ? "" : ", ").append(tab.getClass().getMethod("name").invoke(tab)).append('=').append(full);
            }
            if (full < size) {
                out.append(out.length() == 0 ? "" : ", ").append("empty=").append(size - full);
            }
        }
        return out.toString().startsWith("empty") && !out.toString().contains(",") ? "" : out.toString();
    }

    /** The class of a recipe of the game's list that makes the stack, or none. */
    private static String crafted(ItemStack stack) {
        for (Object each : CraftingManager.getInstance().getRecipes()) {
            ItemStack made = ((Recipe) each).getResult();
            if (made != null && made.id == stack.id && (made.getMetadata() == stack.getMetadata() || !stack.getItem().hasCustomData())) {
                return "a recipe of " + each.getClass().getName().replaceFirst("^era125[.]", "");
            }
        }
        return "";
    }
}
