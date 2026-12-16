package lazuli.loader.adapter.bridge125.api.era;

import java.net.URL;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.security.cert.Certificate;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The code source a 1.2.5 mod's class reports. The loader runs a translated archive from a copy among its
 * own files; a mod that finds its archive through {@code getProtectionDomain().getCodeSource()} (Forestry
 * reads its plugins out of it, and skips that archive when it scans the mods folder) is shown the archive
 * the player installed, as under Forge.
 */
public final class CodeSources {
    /** The translated copy's SHA-256, which names the file the loader runs it from, to the installed archive. */
    private static final Map<String, URL> INSTALLED = new HashMap<>();
    private static final Map<Class<?>, ProtectionDomain> DOMAINS = Collections.synchronizedMap(new WeakHashMap<>());

    private CodeSources() {
    }

    /** {@code mod.init}: the translated copies' SHA-256 and the installed archives' URLs. */
    public static synchronized void table(Map<String, String> copies) throws java.net.MalformedURLException {
        for (Map.Entry<String, String> copy : copies.entrySet()) {
            INSTALLED.put(copy.getKey(), new URL(copy.getValue()));
        }
    }

    /** Whether the class is a 1.2.5 mod's, run from a translated copy. */
    public static boolean translated(Class<?> type) {
        ProtectionDomain own = type.getProtectionDomain();
        CodeSource source = own == null ? null : own.getCodeSource();
        return source != null && source.getLocation() != null && installed(source) != null;
    }

    /** The installed archive whose translated copy the code source is, or null. */
    private static synchronized URL installed(CodeSource source) {
        String path = source.getLocation().getPath();
        String name = path.substring(path.lastIndexOf('/') + 1); // <order>-<sha256>.jar
        URL found = null;
        for (Map.Entry<String, URL> copy : INSTALLED.entrySet()) {
            found = name.contains(copy.getKey()) ? copy.getValue() : found;
        }
        return found;
    }

    /** {@code type.getProtectionDomain()}, with the installed archive as the code source of a translated class. */
    public static ProtectionDomain getProtectionDomain(Class<?> type) {
        ProtectionDomain own = type.getProtectionDomain();
        CodeSource source = own == null ? null : own.getCodeSource();
        if (source == null || source.getLocation() == null) {
            return own;
        }
        URL installed = installed(source);
        return installed == null ? own : DOMAINS.computeIfAbsent(type, t -> new ProtectionDomain(
                new CodeSource(installed, (Certificate[]) null), own.getPermissions(), t.getClassLoader(),
                own.getPrincipals()));
    }
}
