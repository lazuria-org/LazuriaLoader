package lazuria.mods.bridge125.api.fml.common;

import java.util.ArrayList;
import java.util.List;
import lazuria.mods.bridge125.api.BaseMod;
import lazuria.mods.bridge125.api.ModLoader;
import lazuria.mods.bridge125.api.fml.common.modloader.ModLoaderModContainer;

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
