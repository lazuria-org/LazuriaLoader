package lazuria.mods.patches.forestry;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Map;
import lazuria.api.AdapterContext;
import lazuria.mods.patches.GuestMessages;
import lazuria.mods.patches.GuestTickPatch;

/** Forestry's in-game hook does just one job: give the local player's backpacks a turn to resupply. */
public final class ResupplyPatch extends GuestTickPatch {
    private static final String SHA = "945d9bf8fae160b7d6fa67c360de6281b45d951ed8fc4e68c7db14bb42ddb712";
    private Object forestry;
    private Method tick;

    @Override
    public String id() {
        return "mod-patch.forestry-resupply";
    }

    @Override
    protected String version() {
        return "Forestry 1.4.8.6";
    }

    @Override
    protected Map<String, String> targets() {
        return Collections.emptyMap(); // the archive is matched before translation
    }

    @Override
    public void configure(AdapterContext context) {
        if (GuestMessages.plays(context, SHA)) {
            super.configure(context);
        }
    }

    @Override
    protected void bind(ClassLoader game) throws ReflectiveOperationException {
        Class<?> loader = Class.forName("lazuria.mods.bridge125.api.ModLoader", true, game);
        find((Iterable<?>) loader.getMethod("getLoadedMods").invoke(null));
    }

    void find(Iterable<?> mods) throws ReflectiveOperationException {
        for (Object mod : mods) {
            if (mod.getClass().getSimpleName().equals("mod_Forestry")) {
                forestry = mod;
                tick = method(mod.getClass(), "onTickInGame", 2);
                return;
            }
        }
        throw new ClassNotFoundException("mod_Forestry is not among the loaded mods");
    }

    @Override
    protected void guestTick(Object player, Object minecraft) throws ReflectiveOperationException {
        // The guest's tick supplies the view. The handler itself checks the open menu and backpack mode.
        tick.invoke(forestry, 0.0f, minecraft);
    }
}
