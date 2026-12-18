package lazuli.loader.host.ornithe;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.discovery.ModCandidateImpl;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.metadata.BuiltinModMetadata;
import net.fabricmc.loader.impl.metadata.DependencyOverrides;
import net.fabricmc.loader.impl.metadata.VersionOverrides;

/**
 * Rule {@code mods.classic-container} (loader/docs/RESOLVER.md, "Ids"): the owner of the {@code modloader}
 * namespace. When ModLoader and StationAPI share the game, the classic mods' blocks and items are named
 * {@code modloader:<kind>_<id>} in StationAPI's registries, and a StationAPI mod asks Fabric for the mod of a
 * name's namespace: AlwaysMoreItems leaves an item whose namespace has no mod out of its list, and writes an
 * error for each frame a tooltip of one is drawn. Fabric gets a mod of that id, named ModLoader, with no files.
 */
final class ClassicContainer {
    static final String ID = "modloader";

    private ClassicContainer() {
    }

    /** Adds the mod to Fabric's, once the classic mods are on the class path; a mod that has the id keeps it. */
    @SuppressWarnings("unchecked") // Fabric's own fields, of these types
    static void addClassicMod(ClassLoader loader) {
        FabricLoaderImpl fabric = FabricLoaderImpl.INSTANCE;
        if (loader.getResource("ModLoader.class") == null || !fabric.isModLoaded("stationapi")
                || fabric.isModLoaded(ID)) {
            return;
        }
        try {
            ModContainerImpl made = classicMod(Files.createDirectories(fabric.getGameDir().resolve(".lazuli")
                    .resolve(ID)));
            ((List<ModContainerImpl>) value(fabric, "mods")).add(made);
            ((Map<String, ModContainerImpl>) value(fabric, "modMap")).put(ID, made);
        } catch (ReflectiveOperationException | IOException | RuntimeException error) {
            throw new IllegalStateException("mods.classic-container: Fabric's mods unreadable: " + error, error);
        }
    }

    /** The mod's container; its root is {@code empty}, a folder with nothing in it. */
    static ModContainerImpl classicMod(Path empty) throws ReflectiveOperationException {
        ModMetadata metadata = new BuiltinModMetadata.Builder(ID, "1").setName("ModLoader")
                .setDescription("The blocks and items of the ModLoader and Forge mods").build();
        Method builtin = ModCandidateImpl.class.getDeclaredMethod("createBuiltin", GameProvider.BuiltinMod.class,
                VersionOverrides.class, DependencyOverrides.class);
        builtin.setAccessible(true);
        Constructor<DependencyOverrides> none = DependencyOverrides.class.getConstructor(Path.class);
        return new ModContainerImpl((ModCandidateImpl) builtin.invoke(null, new GameProvider.BuiltinMod(
                Collections.singletonList(empty), metadata), new VersionOverrides(), none.newInstance(empty)));
    }

    private static Object value(FabricLoaderImpl fabric, String name) throws ReflectiveOperationException {
        Field field = FabricLoaderImpl.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(fabric);
    }
}
