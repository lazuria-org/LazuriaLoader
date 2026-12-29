package lazuria.mods.bridge125;

import java.lang.reflect.Method;
import java.util.Collections;

public final class Era125CompactorTests {
    private Era125CompactorTests() {
    }

    public static void testTheCounterCannotSaveTagsOrShortStacks() throws Exception {
        ClassLoader game = Bridge125Tests.client(Collections.emptyMap());
        Bridge125Tests.Game beta = new Bridge125Tests.Game(Bridge125Tests.mappings("clientOfficial"), game);
        beta.staticField("C_81592558", "f_44428008");
        Method compact = game.loadClass("lazuria.mods.bridge125.api.era.ItemStacks")
                .getMethod("compactable", game.loadClass("iz"));
        Object crop = beta.stack(1, 15);
        if (!(Boolean) compact.invoke(null, crop) || (Boolean) compact.invoke(null, beta.stack(1, 16))
                || (Boolean) compact.invoke(null, beta.stack(325, 1))) {
            throw new AssertionError("size or stack limit");
        }
        crop.getClass().getField("lazuria$tag").set(crop, beta.type("C_74087615").getConstructor().newInstance());
        if ((Boolean) compact.invoke(null, crop)) {
            throw new AssertionError("a numeric counter would discard the tag");
        }
    }
}
