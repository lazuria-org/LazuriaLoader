package lazuria.mods.bridge125.translate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * Class files of the JDK and of the libraries the game ships on the class path beside it (LWJGL,
 * JInput, the sound system), read through the system class loader. A 1.2.5 mod names them unchanged.
 */
final class PlatformClasses {
    private static final String[] PACKAGES = {"java/", "javax/", "org/lwjgl/", "net/java/games/input/",
        "paulscode/sound/"};
    private final Map<String, byte[]> read = new HashMap<>();

    /** The class file, or {@code null} when it is not a platform class or is absent. */
    byte[] bytes(String name) {
        boolean platform = false;
        for (String prefix : PACKAGES) {
            platform |= name.startsWith(prefix);
        }
        if (!platform) {
            return null;
        }
        if (!read.containsKey(name)) {
            read.put(name, load(name));
        }
        return read.get(name);
    }

    private static byte[] load(String name) {
        try (InputStream in = ClassLoader.getSystemResourceAsStream(name + ".class")) {
            if (in == null) {
                return null;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0;) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        } catch (IOException error) {
            return null;
        }
    }
}
