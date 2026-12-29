package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

public final class Era125SupplyTests {
    private Era125SupplyTests() {
    }

    public static void testOnlyTheFacingRowSuppliesTheRecipe() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object log = beta.stack(1, 3);
        Class<?> sided = game.loadClass("lazuria.mods.bridge125.api.forge.ISidedInventory");
        Object chest = Proxy.newProxyInstance(game, new Class<?>[] {sided}, (self, method, args) -> {
            switch (method.getName()) {
                case "getStartInventorySide": return 4;
                case "getSizeInventorySide": return (Integer) args[0] == 3 ? 4 : 0;
                case "a": return 20;
                case "f_":
                    if ((Integer) args[0] == 6) {
                        return log;
                    }
                    throw new AssertionError("read a hidden slot");
                default: throw new AssertionError(method);
            }
        });
        Method read = game.loadClass("lazuria.mods.bridge125.api.era.Inventories")
                .getMethod("exposed", game.loadClass("lw"), int.class, int.class);
        if (read.invoke(null, chest, 3, 3) != null || read.invoke(null, chest, 8, 3) != null
                || read.invoke(null, chest, 6, 2) != null || read.invoke(null, chest, 6, 3) != log) {
            throw new AssertionError("wrong row");
        }
    }
}
