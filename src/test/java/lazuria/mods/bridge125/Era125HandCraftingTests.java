package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.util.Collections;

public final class Era125HandCraftingTests {
    private enum Cart {
        BASIC, TANK, CHEST
    }

    private Era125HandCraftingTests() {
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
