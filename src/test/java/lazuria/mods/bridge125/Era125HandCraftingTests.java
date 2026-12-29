package lazuria.mods.bridge125;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import lazuria.mods.stationapi.compat.recipes.RecipeList;
import lazuria.mods.stationapi.compat.recipes.RecipePlan;

public final class Era125HandCraftingTests {
    private enum Cart {
        BASIC, TANK, CHEST
    }

    private Era125HandCraftingTests() {
    }

    public static void testThePlanCannotChooseTheOtherDrawing() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> shaped = game.loadClass("is");
        Class<?> stack = game.loadClass("iz");
        RecipeList recipes = new RecipeList(Collections.emptyList());
        String[] owners = {"bridge-1.2.5:tool", "classic:wand"};
        for (int i = 0; i < 2; i++) {
            Object cells = Array.newInstance(stack, 2);
            Array.set(cells, i, stack.getConstructor(int.class, int.class, int.class).newInstance(1, 1, -i));
            Array.set(cells, 1 - i, beta.stack(2, 1));
            Object recipe = shaped.getConstructor(int.class, int.class, cells.getClass(), stack)
                    .newInstance(2, 1, cells, beta.stack(3 + i, 1));
            recipes.add(recipe);
            recipes.owners.put(recipe, owners[i]);
        }
        Method order = game.loadClass("lazuria.mods.bridge125.api.DrawnRecipes").getDeclaredMethod("order", List.class);
        order.setAccessible(true);
        order.invoke(null, RecipePlan.readers(recipes));
        Method matches = shaped.getMethod("a", game.loadClass("mq"));
        for (int i = 0; i < 2; i++) {
            Object[] cells = new Object[9];
            cells[4 + i] = beta.stack(1, 1);
            cells[5 - i] = beta.stack(2, 1);
            Object grid = beta.grid(cells);
            if (!owners[i].equals(recipes.owners.get(recipes.get(i))) || !(Boolean) matches.invoke(recipes.get(i), grid)
                    || (Boolean) matches.invoke(recipes.get(1 - i), grid)) {
                throw new AssertionError("the plan sees only the drawn recipe with its own owner");
            }
            cells[4 + i] = stack.getConstructor(int.class, int.class, int.class).newInstance(1, 1, 1);
            if (!(Boolean) matches.invoke(recipes.get(1), beta.grid(cells))) {
                throw new AssertionError("a different metadata has no rival");
            }
        }
    }

    public static void testAnEmptyUpgradeNeedsNoChargeTransfer() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> craft = game.loadClass("lazuria.mods.bridge125.api.era.machines.HandCrafting");
        Method check = craft.getMethod("automatic", game.loadClass("lw"), game.loadClass("iz"));
        Method type = beta.method("C_88708284", "m_23235460", "()Lnet/minecraft/unmapped/C_98888256;");
        Method register = craft.getMethod("charged", beta.type("C_98888256"), String.class);
        Object[] inputs = new Object[9];
        for (int i : new int[] {0, 1, 3, 4}) {
            inputs[i] = beta.stack(2, 1);
        }
        Object result = beta.stack(3, 1);
        register.invoke(null, type.invoke(inputs[0]), "energy");
        register.invoke(null, type.invoke(result), "energy");
        Object tag = game.loadClass("nu").getConstructor().newInstance();
        inputs[4].getClass().getField("lazuria$tag").set(inputs[4], tag);
        for (int energy : new int[] {0, 17, 0}) {
            tag.getClass().getMethod("a", String.class, int.class).invoke(tag, "energy", energy);
            if (check.invoke(null, beta.grid(inputs), result) != (energy == 0 ? result : null)) {
                throw new AssertionError("charge on the last ingredient");
            }
        }
    }

    public static void testARecipeThatNeedsThePlayerKeepsItsIngredients() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Class<?> craft = game.loadClass("lazuria.mods.bridge125.api.era.machines.HandCrafting");
        Class<?> item = beta.type("C_98888256");
        Method check = craft.getMethod("automatic", game.loadClass("lw"), game.loadClass("iz"));
        Method type = beta.method("C_88708284", "m_23235460", "()Lnet/minecraft/unmapped/C_98888256;");
        Object tool = beta.stack(1, 1);
        Object star = beta.stack(2, 1);
        Object larger = beta.stack(3, 1);
        Object basic = beta.stack(4, 1);
        Object tank = beta.stack(5, 1);
        Object chest = beta.stack(12, 1);
        craft.getMethod("tool", item).invoke(null, type.invoke(tool));
        craft.getMethod("charged", item).invoke(null, type.invoke(star));
        craft.getMethod("charged", item).invoke(null, type.invoke(larger));
        Method cart = craft.getMethod("cart", item, Enum.class);
        cart.invoke(null, type.invoke(basic), Cart.BASIC);
        cart.invoke(null, type.invoke(tank), Cart.TANK);
        cart.invoke(null, type.invoke(chest), Cart.CHEST);
        for (Object[] pair : new Object[][] {{tool, basic}, {star, larger}, {chest, basic}, {tank, tank},
                {basic, tank, tank}, {basic, star, star}}) {
            Object[] inputs = new Object[9];
            inputs[5] = pair[0];
            Object output = check.invoke(null, beta.grid(inputs), pair[1]);
            if (output != (pair.length == 3 ? pair[2] : null) || beta.sizeOf(pair[0]) != 1) {
                throw new AssertionError("unsafe automatic recipe or blocked plain craft");
            }
        }
    }
}
