package lazuria.mods.jarmodagent;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import lazuria.api.AdapterContext;
import lazuria.api.Archive;
import lazuria.api.ClassTransform;
import lazuria.api.LoaderException;
import lazuria.api.Mappings;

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
    private final boolean redirected;
    /** The official view handed out, held here: a class pool keeps only a weak reference to its loader. */
    private ClassLoader view;

    Translation(AdapterContext context) {
        this.context = context;
        this.mappings = context.mappings();
        String runtime = mappings.runtimeNamespace();
        this.needed = !runtime.endsWith("Official") && !runtime.equals("official");
        redirected = context.mappings().reflectionNames("official") != null;
    }

    /** Whether the runtime names are not the official ones. */
    boolean needed() {
        return needed;
    }

    /**
     * The {@code PATCH} priority of a transform the agent runs: under translated names, and on a Java whose hidden
     * fields need redirects under the official ones too, before the other adapters' patches of the same classes (the
     * reflection redirects of jar-mod code), so the agent's
     * transformers see each class as its jar-mod wrote it, as they do when the agent loads it.
     */
    int priority(int official) {
        return needed || redirected ? official - 100 : official;
    }

    /** A game class in official names, by its official name; {@code null} for a class the game does not have. */
    byte[] gameClass(String official) {
        if (!needed) {
            return context.gameClassBytes(official);
        }
        byte[] runtime = context.gameClassBytes(mappings.mapClass("official", official));
        return runtime == null ? null : require(mappings.toNamespace("official", runtime));
    }

    /**
     * A class loader over {@code parent} that serves the game's classes as resources in official names, for
     * the agent's class pools (LegacyFix reads the Minecraft class's applet field name from its pool and
     * writes it into the official class it patches); {@code parent} itself under official names.
     */
    ClassLoader officialView(ClassLoader parent) {
        if (!needed) {
            return parent;
        }
        view = new ClassLoader(parent) {
            @Override
            public URL getResource(String name) {
                byte[] bytes = official(name);
                if (bytes == null) {
                    return super.getResource(name);
                }
                try {
                    return new URL(null, "lazuria-official:/" + name, new URLStreamHandler() {
                        @Override
                        protected URLConnection openConnection(URL url) {
                            return new URLConnection(url) {
                                @Override
                                public void connect() {
                                }

                                @Override
                                public InputStream getInputStream() {
                                    return new ByteArrayInputStream(bytes);
                                }
                            };
                        }
                    });
                } catch (MalformedURLException error) {
                    throw new IllegalStateException(error);
                }
            }

            @Override
            public InputStream getResourceAsStream(String name) {
                byte[] bytes = official(name);
                return bytes == null ? super.getResourceAsStream(name) : new ByteArrayInputStream(bytes);
            }
        };
        return view;
    }

    private byte[] official(String resource) {
        return resource.endsWith(".class") ? gameClass(resource.substring(0, resource.length() - 6)) : null;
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
