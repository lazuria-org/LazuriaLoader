package lazuli.loader.core.mapping;

import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;

/** Remaps the classes of an entry map and passes the other entries through hooks. */
public final class ArchiveRemap {
    private ArchiveRemap() {
    }

    /**
     * @param resourceHook rewrites a non-class entry, or returns null to keep it
     * @param classHook sees each remapped class by its new name, or returns null to keep it
     */
    public static TreeMap<String, byte[]> remap(Map<String, byte[]> entries, Names names,
            BiFunction<String, byte[], byte[]> resourceHook, BiFunction<String, byte[], byte[]> classHook) {
        TreeRemapper remapper = new TreeRemapper(names);
        TreeMap<String, byte[]> out = new TreeMap<>();
        TreeMap<String, byte[]> sorted = new TreeMap<>(entries);
        for (String path : sorted.navigableKeySet()) {
            byte[] value = sorted.get(path);
            if (path.endsWith(".class") && !path.startsWith("META-INF/")) {
                String name = path.substring(0, path.length() - 6);
                String mapped = names.mapClass(name);
                byte[] bytes = remapClass(value, remapper);
                byte[] hooked = classHook == null ? null : classHook.apply(mapped, bytes);
                out.put(mapped + ".class", hooked == null ? bytes : hooked);
            } else {
                byte[] hooked = resourceHook == null ? null : resourceHook.apply(path, value);
                out.put(path, hooked == null ? value : hooked);
            }
        }
        return out;
    }

    public static byte[] remapClass(byte[] bytes, TreeRemapper remapper) {
        ClassReader reader = new ClassReader(bytes);
        ClassWriter writer = new ClassWriter(0);
        reader.accept(new ClassRemapper(writer, remapper), 0);
        return writer.toByteArray();
    }
}
