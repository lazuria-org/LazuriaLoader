package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

public final class Era125CollectTests {
    private Era125CollectTests() {
    }

    public static void testOneFilterMayMatchTwoStrains() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object first = beta.stack(1, 62);
        Object stock = beta.stack(1, 8);
        Object tag = beta.type("C_74087615").getConstructor().newInstance();
        stock.getClass().getField("lazuria$tag").set(stock, tag);
        int[] calls = {0};
        Object chest = Proxy.newProxyInstance(game, new Class<?>[] {game.loadClass("lw")}, (self, method, args) -> {
            if (method.getName().equals("f_")) {
                return stock;
            }
            if (method.getName().equals("a") && (Integer) args[1] == 2) {
                return ++calls[0] == 1 ? null : beta.stack(1, 1);
            }
            throw new AssertionError(method);
        });
        Method take = game.loadClass("lazuria.mods.bridge125.api.era.Inventories")
                .getMethod("collect", game.loadClass("lw"), int.class, int.class, game.loadClass("iz"));
        if ((Integer) take.invoke(null, chest, 1, 4, first) != 0 || calls[0] != 0) {
            throw new AssertionError("different tags");
        }
        first.getClass().getField("lazuria$tag").set(first, tag);
        if ((Integer) take.invoke(null, chest, 1, 4, first) != 0
                || (Integer) take.invoke(null, chest, 1, 4, first) != 1) {
            throw new AssertionError("credited items the chest kept");
        }
    }
}
