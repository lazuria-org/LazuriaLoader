package lazuli.loader.adapter.jarmodagent;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import lazuli.loader.spi.LoaderException;

/**
 * The transform library inside the player's own JarModAgent archive (ClassTransform), driven by
 * reflection from a class loader of its own, so the loader ships none of it and the transforms
 * run on the same library the original launch uses. One manager holds every transformer, as the
 * agent's own does.
 */
final class AgentLibrary implements AutoCloseable {
    static final String PACKAGE = "net.lenni0451.classtransform.";
    /** The one library class transformed code calls at run time. */
    static final String CALLBACK = "net/lenni0451/classtransform/InjectionCallback.class";
    /**
     * Set when the resolver's plan covers several ecosystems (loader/docs/RESOLVER.md). The
     * transforms then run after every mixin, and one whose target another mod's mixin already took
     * is logged by the library and skipped, where the library would end the process.
     */
    private static final String SEVERAL_ECOSYSTEMS = "lazuli.loader.resolve.ids";

    private final URLClassLoader loader;
    private final Object manager;
    private final Method transform;

    /**
     * @param agentJar the player's JarModAgent archive
     * @param classes class files by internal name, for the transformers and the classes they target
     */
    AgentLibrary(Path agentJar, Function<String, byte[]> classes) throws IOException {
        loader = new URLClassLoader(new URL[] {agentJar.toUri().toURL()}, AgentLibrary.class.getClassLoader());
        try {
            Class<?> providerType = loader.loadClass(PACKAGE + "utils.tree.IClassProvider");
            Object provider = Proxy.newProxyInstance(loader, new Class<?>[] {providerType}, (proxy, method, args) -> {
                if (method.getName().equals("getClass") && args != null && args.length == 1) {
                    String name = ((String) args[0]).replace('.', '/');
                    byte[] bytes = classes.apply(name);
                    if (bytes == null) {
                        throw new ClassNotFoundException(name);
                    }
                    return bytes;
                }
                if (method.getName().equals("getAllClasses")) {
                    return Collections.emptyMap();
                }
                return method.getDeclaringClass() == Object.class ? method.invoke(this, args) : null;
            });
            Class<?> managerType = loader.loadClass(PACKAGE + "TransformerManager");
            manager = managerType.getConstructor(providerType).newInstance(provider);
            transform = managerType.getMethod("transform", String.class, byte[].class);
            preprocessor(managerType, PACKAGE + "mixinstranslator.MixinsTranslator");
            continueAfterMixins(managerType);
        } catch (ReflectiveOperationException error) {
            close();
            throw new LoaderException("jarmodagent.library", agentJar + ": not a JarModAgent archive the adapter can "
                    + "drive (" + error + ")", error);
        }
    }

    /**
     * With several ecosystems, a transform whose target is gone (another mod's mixin, applied first, took it:
     * UniTweaks' front view over FrontViewMod's) is logged by the library and skipped, where the library would
     * end the process: the code the mixin left stands (rule {@code classes.agent-after-mixins}).
     */
    private void continueAfterMixins(Class<?> managerType) throws ReflectiveOperationException {
        if (System.getProperty(SEVERAL_ECOSYSTEMS) == null) {
            return;
        }
        Class<?> strategy = loader.loadClass(PACKAGE + "utils.FailStrategy");
        managerType.getMethod("setFailStrategy", strategy).invoke(manager, strategy.getField("CONTINUE").get(null));
    }

    /** Mixin-annotated transformers go through the library's translator when the archive has one. */
    private void preprocessor(Class<?> managerType, String name) throws ReflectiveOperationException {
        Class<?> type;
        try {
            type = loader.loadClass(name);
        } catch (ClassNotFoundException absent) {
            return;
        }
        Class<?> api = loader.loadClass(PACKAGE + "transformer.IAnnotationHandlerPreprocessor");
        managerType.getMethod("addTransformerPreprocessor", api).invoke(manager, type.getConstructor().newInstance());
    }

    /** Registers a transformer class (internal name). */
    void addTransformer(String name) {
        call("addTransformer", new Class<?>[] {String.class}, name.replace('/', '.'));
    }

    /** The classes the registered transformers target, internal names, sorted. */
    Set<String> targets() {
        TreeSet<String> out = new TreeSet<>();
        for (Object name : (Set<?>) call("getTransformedClasses", new Class<?>[0])) {
            out.add(((String) name).replace('.', '/'));
        }
        return out;
    }

    /** One class through the registered transformers; {@code null} when it is unchanged. */
    byte[] transform(String name, byte[] bytes) {
        try {
            byte[] out = (byte[]) transform.invoke(manager, name.replace('/', '.'), bytes);
            return out == null || java.util.Arrays.equals(out, bytes) ? null : out;
        } catch (InvocationTargetException error) {
            throw new LoaderException("jarmodagent.transform", name + ": " + error.getCause(), error.getCause());
        } catch (IllegalAccessException error) {
            throw new LoaderException("jarmodagent.transform", name + ": " + error, error);
        }
    }

    private Object call(String method, Class<?>[] types, Object... args) {
        try {
            return manager.getClass().getMethod(method, types).invoke(manager, args);
        } catch (InvocationTargetException error) {
            throw new LoaderException("jarmodagent.library", method + ": " + error.getCause(), error.getCause());
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("jarmodagent.library", method + ": " + error, error);
        }
    }

    @Override
    public void close() throws IOException {
        loader.close();
    }
}
