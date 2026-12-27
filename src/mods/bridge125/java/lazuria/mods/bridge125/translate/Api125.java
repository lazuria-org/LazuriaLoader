package lazuria.mods.bridge125.translate;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Where the 1.2.5 ModLoader, Forge and Forge ModLoader (FML) API classes a mod names move: to the
 * bridge's own classes below {@link #ROOT}.
 */
public final class Api125 {
    /** Where the bridge's own 1.2.5 API classes live; the Forge 1.2.5 API keeps its package below it. */
    public static final String ROOT = "lazuria/mods/bridge125/api/";

    /** The relocated classes that do not keep their name, by their 1.2.5 name. */
    private static final Map<String, String> EXACT;

    static {
        Map<String, String> api = new HashMap<>();
        for (String type : new String[] {"BaseMod", "ModLoader", "ModTextureStatic", "MLProp", "SidedProxy"}) {
            api.put(type, ROOT + type);
        }
        api.put(Fml.PACKAGE + "common/ReflectionHelper", ROOT + "fml/common/PrivateFields");
        api.put("forge/EnumHelper", ROOT + "forge/Enums");
        EXACT = Collections.unmodifiableMap(api);
    }

    private Api125() {
    }

    /**
     * The bridge's name for a 1.2.5 API class: ModLoader's {@code BaseMod} and {@code ModLoader} and
     * its annotations, a class of the Forge 1.2.5 API ({@code forge/}) moved under {@link #ROOT}, or
     * one of FML's ({@code cpw/mods/fml/}) moved to {@code ROOT/fml/}; else {@code null}. Whether the
     * bridge provides that class is a separate question.
     */
    public static String of(String name) {
        String exact = EXACT.get(name);
        return exact != null ? exact : name.startsWith("forge/") ? ROOT + name
                : name.startsWith(Fml.PACKAGE) ? ROOT + "fml/" + name.substring(Fml.PACKAGE.length()) : null;
    }
}
