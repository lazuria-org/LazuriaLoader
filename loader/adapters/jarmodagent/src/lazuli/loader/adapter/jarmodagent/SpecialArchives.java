package lazuli.loader.adapter.jarmodagent;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import lazuli.loader.spi.AdapterContext;
import lazuli.loader.spi.Archive;
import lazuli.loader.spi.ClassTransform;
import lazuli.loader.spi.Severity;

/**
 * The archives JarModAgent starts itself, which the launcher withheld from Fabric for this adapter
 * ({@code lazuli.loader.launch.withheld}, owner {@code jarmodagent-special}). As the agent does, the
 * player's own {@code SpecialPatcher} is handed each archive ({@code handleSpecialMod}) and then
 * started ({@code postHandle}) with an {@code Instrumentation} stand-in whose system class path is a
 * class loader of the adapter's; the special transformers it builds then run over every game class,
 * fed each class by its dotted name, as the agent's class-file transformer feeds them. The archives
 * also join the game's class path, for the classes patched code calls.
 */
final class SpecialArchives {
    static final String OWNER = "jarmodagent-special";
    private static final String PATCHER = "farn.jarmodagent.SpecialPatcher";

    /**
     * The agent's class loader: its archive, then whatever the agent appends to "the system class
     * path". It looks in its own archives first, so the libraries a special archive brings (its own
     * javassist) are the ones it runs with, as on the agent's system class path, whatever copies the
     * game's class loader can also see.
     */
    private static final class AgentLoader extends URLClassLoader {
        AgentLoader(Path agentJar) throws IOException {
            super(new URL[] {agentJar.toUri().toURL()}, SpecialArchives.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null && !name.startsWith("java.")) {
                    try {
                        c = findClass(name);
                    } catch (ClassNotFoundException notOwn) {
                        c = null;
                    }
                }
                if (c == null) {
                    return super.loadClass(name, resolve);
                }
                if (resolve) {
                    resolveClass(c);
                }
                return c;
            }
        }

        void append(File file) throws IOException {
            addURL(file.toURI().toURL());
        }
    }

    private SpecialArchives() {
    }

    /** True for an archive the launcher withheld for this adapter. */
    static boolean withheld(Archive archive) {
        String value = System.getProperty("lazuli.loader.launch.withheld", "");
        for (String entry : value.split(File.pathSeparator)) {
            int eq = entry.indexOf('=');
            if (eq > 0 && entry.substring(0, eq).equals(OWNER)
                    && archive.path().toAbsolutePath().normalize().toString().equals(entry.substring(eq + 1))) {
                return true;
            }
        }
        return false;
    }

    static void start(AdapterContext context, List<Archive> special, Path agentJar, Translation names)
            throws IOException {
        AgentLoader loader = new AgentLoader(agentJar);
        List<Object> transformers;
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        // the agent's class pools read game classes through the context loader: give them official names
        thread.setContextClassLoader(names.officialView(previous));
        try {
            Class<?> patcher = loader.loadClass(PATCHER);
            for (Archive archive : special) {
                patcher.getMethod("handleSpecialMod", JarFile.class).invoke(null, new JarFile(archive.path().toFile()));
            }
            Class<?> instrumentation = Class.forName("java.lang.instrument.Instrumentation");
            Object stand = Proxy.newProxyInstance(loader, new Class<?>[] {instrumentation}, (proxy, method, args) -> {
                if (method.getName().equals("appendToSystemClassLoaderSearch")) {
                    loader.append(new File(((JarFile) args[0]).getName()));
                    return null;
                }
                return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
            });
            patcher.getMethod("postHandle", instrumentation).invoke(null, stand);
            transformers = new ArrayList<>((List<?>) patcher.getField("specialTransformer").get(null));
        } catch (InvocationTargetException error) {
            throw context.diagnostics().fatal("jarmodagent.special", special.toString(), "the agent could not start "
                    + "its special archives: " + error.getCause());
        } catch (ReflectiveOperationException error) {
            throw context.diagnostics().fatal("jarmodagent.special", agentJar.toString(), "not a JarModAgent archive "
                    + "with special archives (" + error + ")");
        } finally {
            thread.setContextClassLoader(previous);
        }
        for (Archive archive : special) {
            context.classPath().add(names.classPath(archive));
            context.diagnostics().log(Severity.INFO, "special archive " + archive.fileName() + " started by the agent: "
                    + transformers.size() + " transformer(s)");
        }
        if (!transformers.isEmpty()) {
            context.transforms().register("special", ClassTransform.Phase.PATCH, names.priority(10), ClassTransform.Scope.GAME,
                    gameClasses(context, names), names.runtime((name, bytes) -> transform(transformers, name, bytes)));
        }
    }

    /** Each special transformer in turn, as the agent chains them; {@code null} when none changed the class. */
    private static byte[] transform(List<Object> transformers, String name, byte[] bytes) {
        byte[] current = bytes;
        boolean changed = false;
        for (Object t : transformers) {
            try {
                Method m = t.getClass().getMethod("transform", String.class, byte[].class);
                byte[] out = (byte[]) m.invoke(t, name.replace('/', '.'), current);
                if (out != null) {
                    current = out;
                    changed = true;
                }
            } catch (InvocationTargetException error) {
                throw new IllegalStateException(name + ": " + error.getCause(), error.getCause());
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException(name + ": " + error, error);
            }
        }
        return changed ? current : null;
    }

    /** The game JAR's classes, internal names: the archive the game's main class comes from. */
    private static TreeSet<String> gameClasses(AdapterContext context, Translation names) throws IOException {
        TreeSet<String> out = new TreeSet<>();
        URL main = context.classPath().gameLoader().getResource("net/minecraft/client/Minecraft.class");
        if (main == null || !main.getProtocol().equals("jar")) {
            return out;
        }
        String file = main.getPath().substring("file:".length(), main.getPath().indexOf("!/"));
        try (ZipFile zip = new ZipFile(new File(java.net.URLDecoder.decode(file, "UTF-8")))) {
            for (ZipEntry e : java.util.Collections.list(zip.entries())) {
                String name = e.getName().endsWith(".class") ? e.getName().substring(0, e.getName().length() - 6) : null;
                if (name != null) {
                    // the game JAR names its classes in official names, or in runtime names once remapped
                    out.add(context.gameClassBytes(name) == null ? names.runtimeName(name) : name);
                }
            }
        }
        return out;
    }
}
