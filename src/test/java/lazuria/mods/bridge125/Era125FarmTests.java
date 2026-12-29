package lazuria.mods.bridge125;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Collections;

public final class Era125FarmTests {
    private Era125FarmTests() {
    }

    public static void testHarvestBesideASingleItemFilter() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Object[] slots = {null};
        boolean[] refuse = {true};
        Object filter = Proxy.newProxyInstance(game, new Class<?>[] {game.loadClass("lw")}, (self, method, args) -> {
            switch (method.getName()) {
                case "d": return 1;
                case "a":
                    if (args == null) {
                        return 1;
                    }
                    if (!refuse[0]) {
                        slots[0] = args[1];
                    }
                    return null;
                case "f_": return slots[0];
                case "y_": return null;
                default: throw new AssertionError(method);
            }
        });
        Object[] outputs = (Object[]) Array.newInstance(game.loadClass("iz"), 1);
        outputs[0] = beta.stack(1, 2);
        Method store = game.loadClass("lazuria.mods.bridge125.api.era.Inventories")
                .getMethod("storeOutput", game.loadClass("ow"), game.loadClass("lw"), outputs.getClass(), int.class);
        store.invoke(null, null, filter, outputs, 0);
        if (beta.sizeOf(outputs[0]) != 2) {
            throw new AssertionError("refused");
        }
        refuse[0] = false;
        store.invoke(null, null, filter, outputs, 0);
        store.invoke(null, null, filter, outputs, 0);
        if (beta.sizeOf(outputs[0]) != 1 || beta.sizeOf(slots[0]) != 1) {
            throw new AssertionError("one space");
        }
        slots[0] = null;
        store.invoke(null, null, filter, outputs, 0);
        if (outputs[0] != null || beta.sizeOf(slots[0]) != 1) {
            throw new AssertionError("last item");
        }
    }
}
