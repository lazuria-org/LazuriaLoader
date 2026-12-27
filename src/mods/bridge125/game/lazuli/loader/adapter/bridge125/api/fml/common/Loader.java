package lazuli.loader.adapter.bridge125.api.fml.common;

import java.util.ArrayList;
import java.util.List;
import lazuli.loader.adapter.bridge125.api.BaseMod;
import lazuli.loader.adapter.bridge125.api.ModLoader;
import lazuli.loader.adapter.bridge125.api.fml.common.modloader.ModLoaderModContainer;

/** Forge ModLoader's mod list: a container for each loaded 1.2.5 mod, in load order. */
public final class Loader {
    private Loader() {
    }

    public static List<ModContainer> getModList() {
        List<ModContainer> mods = new ArrayList<>();
        for (BaseMod mod : ModLoader.getLoadedMods()) {
            mods.add(ModLoaderModContainer.findContainerFor(mod));
        }
        return mods;
    }

    public static boolean isModLoaded(String name) {
        return ModLoader.isModLoaded(name);
    }
}
