package lazuli.loader.host.ornithe;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import org.objectweb.asm.ClassReader;

/**
 * Rule {@code mods.same-mod-entrypoints} (loader/docs/RESOLVER.md, "The same mod"): an entrypoint a mod wrote for
 * a copy the plan does not load leaves with that copy. Two mods that share an id can each give other mods an
 * entrypoint key with its own interface (ModMenu Beta's and Mod Menu Babric's {@code modmenu}); the copy that runs
 * asks for every entrypoint under its key, and one whose class implements the other copy's interface stops the
 * game's start. Before Fabric hands out entrypoints, each whose class extends or implements a class only the
 * archives the plan does not load define is taken out of Fabric's entrypoint table, named; the mod's other
 * entrypoints stay. A launch whose plan loads every archive is unchanged.
 */
final class ForeignEntrypoints {
    private ForeignEntrypoints() {
    }

    /** Takes the entrypoints written for archives the plan does not load out of Fabric's table. */
    static void leaveOut(ClassLoader loader) {
        String blocked = System.getProperty(lazuli.loader.launch.ResolveMods.BLOCKED, "");
        if (blocked.isEmpty()) {
            return;
        }
        try {
            Map<String, String> owners = owners(blocked);
            Field storage = FabricLoaderImpl.class.getDeclaredField("entrypointStorage");
            storage.setAccessible(true);
            Object table = storage.get(FabricLoaderImpl.INSTANCE);
            Field map = table.getClass().getDeclaredField("entryMap");
            map.setAccessible(true);
            for (Map.Entry<?, ?> key : ((Map<?, ?>) map.get(table)).entrySet()) {
                for (Iterator<?> each = ((List<?>) key.getValue()).iterator(); each.hasNext(); ) {
                    Object entry = each.next();
                    Method definition = entry.getClass().getMethod("getDefinition");
                    definition.setAccessible(true);
                    String type = ((String) definition.invoke(entry)).replaceAll("::.*$", "").replace('.', '/');
                    String needed = needs(loader, type, owners);
                    if (needed != null) {
                        each.remove();
                        System.err.println("lazuli-loader: mods.same-mod-entrypoints: entrypoint '" + key.getKey()
                                + "' " + type.replace('/', '.') + " needs " + needed.replace('/', '.') + " of "
                                + owners.get(needed) + ", which the plan does not load; left out");
                    }
                }
            }
        } catch (ReflectiveOperationException | IOException | RuntimeException error) {
            throw new IllegalStateException("mods.same-mod-entrypoints: Fabric's entrypoints unreadable: " + error,
                    error);
        }
    }

    /** Each class the archives the plan does not load define, to its archive's file name. */
    private static Map<String, String> owners(String blocked) throws IOException {
        Map<String, String> out = new HashMap<>();
        for (String archive : blocked.split(java.io.File.pathSeparator)) {
            Path path = Paths.get(archive);
            if (!Files.isRegularFile(path)) {
                continue;
            }
            try (ZipFile zip = new ZipFile(path.toFile())) {
                for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                    String name = e.nextElement().getName();
                    if (name.endsWith(".class")) {
                        out.put(name.substring(0, name.length() - 6), path.getFileName().toString());
                    }
                }
            }
        }
        return out;
    }

    /** The class of a blocked archive the entry class extends or implements, when the game cannot find it. */
    private static String needs(ClassLoader loader, String type, Map<String, String> owners) throws IOException {
        try (InputStream in = loader.getResourceAsStream(type + ".class")) {
            if (in == null) {
                return null;
            }
            ClassReader reader = new ClassReader(in);
            List<String> parents = new java.util.ArrayList<>(java.util.Arrays.asList(reader.getInterfaces()));
            parents.add(reader.getSuperName());
            for (String parent : parents) {
                if (parent != null && owners.containsKey(parent) && loader.getResource(parent + ".class") == null) {
                    return parent;
                }
            }
        }
        return null;
    }
}
