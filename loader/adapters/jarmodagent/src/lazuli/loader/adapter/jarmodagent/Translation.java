package lazuli.loader.adapter.jarmodagent;

import java.io.IOException;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.LoaderException;
import lazuli.loader.spi.Mappings;

/**
 * JarModAgent's transformers name game classes and members by their official names. Under another
 * runtime namespace (intermediary, which StationAPI needs) each class they change is handed to them in
 * official names and its result mapped back to runtime names, and the archives that join the class path
 * are remapped from official names, as jar-mods are. Under official names nothing is translated.
 */
final class Translation {
    private final AdapterContext context;
    private final Mappings mappings;
    private final boolean needed;

    Translation(AdapterContext context) {
        this.context = context;
        this.mappings = context.mappings();
        String runtime = mappings.runtimeNamespace();
        this.needed = !runtime.endsWith("Official") && !runtime.equals("official");
    }

    /** Whether the runtime names are not the official ones. */
    boolean needed() {
        return needed;
    }

    /**
     * The {@code PATCH} priority of a transform the agent runs: under translated names, before the other
     * adapters' patches of the same classes (the reflection redirects of jar-mod code), so the agent's
     * transformers see each class as its jar-mod wrote it, as they do when the agent loads it.
     */
    int priority(int official) {
        return needed ? official - 100 : official;
    }

    /** A game class in official names, by its official name; {@code null} for a class the game does not have. */
    byte[] gameClass(String official) {
        if (!needed) {
            return context.gameClassBytes(official);
        }
        byte[] runtime = context.gameClassBytes(mappings.mapClass("official", official));
        return runtime == null ? null : require(mappings.toNamespace("official", runtime));
    }

    /** A class name the transformers gave, in runtime names. */
    String runtimeName(String official) {
        return needed ? mappings.mapClass("official", official) : official;
    }

    /** The transform under runtime names: the class goes in and comes out in official names. */
    ClassTransform runtime(ClassTransform official) {
        if (!needed) {
            return official;
        }
        return (name, bytes) -> {
            byte[] out = official.transform(mappings.unmapClass("official", name),
                    require(mappings.toNamespace("official", bytes)));
            return out == null ? null : require(mappings.fromNamespace("official", out));
        };
    }

    /** The archive as it joins the class path: remapped from official names when they are not the runtime's. */
    Archive classPath(Archive archive) throws IOException {
        return needed ? mappings.remap(archive, "official") : archive;
    }

    private byte[] require(byte[] bytes) {
        if (bytes == null) {
            throw new LoaderException("jarmodagent.names", "JarModAgent transforms name game members by their"
                    + " official names, and this host cannot translate a class to them; run the pack under official"
                    + " names (runtime-names)");
        }
        return bytes;
    }
}
