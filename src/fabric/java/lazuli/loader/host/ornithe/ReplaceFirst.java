package lazuli.loader.host.ornithe;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lazuli.loader.core.LoaderCore;
import lazuli.loader.core.pipeline.JarModSuper;
import lazuli.loader.spi.LoaderException;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.IExtensionRegistry;
import org.spongepowered.asm.transformers.TreeTransformer;

/**
 * The core's {@code REPLACE} phase where Knot defines a class, ahead of every other class-file
 * transformer: it wraps Knot's Mixin transformer, so a transformer another mod installs the same
 * way (LegacyFix's, which patches the game before Mixin) and Mixin itself see the replaced class,
 * as they see a jar-mod's class in a merged JAR; Fabric's access wideners, which Knot applied to the game's
 * class before, are applied to the replacement. It keeps itself the outermost wrapper: when
 * another wrapper goes around it, the next class re-wraps, and the inner copy steps aside.
 */
final class ReplaceFirst extends TreeTransformer implements IMixinTransformer {
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();
    private static final Set<String> REPLACED = ConcurrentHashMap.newKeySet();
    private final LoaderCore core;
    private final OrnitheHost host;
    private final IMixinTransformer delegate;
    private final Object knot;
    private final Field field;
    private volatile boolean active = true;

    private ReplaceFirst(LoaderCore core, OrnitheHost host, IMixinTransformer delegate, Object knot, Field field) {
        this.core = core;
        this.host = host;
        this.delegate = delegate;
        this.knot = knot;
        this.field = field;
    }

    /** Wraps Knot's current Mixin transformer. */
    static void install(LoaderCore core, OrnitheHost host) {
        try {
            ClassLoader loader = FabricLauncherBase.getLauncher().getTargetClassLoader();
            Field delegateField = loader.getClass().getDeclaredField("delegate");
            delegateField.setAccessible(true);
            Object knot = delegateField.get(loader);
            Field field = knot.getClass().getDeclaredField("mixinTransformer");
            field.setAccessible(true);
            wrap(core, host, knot, field);
        } catch (ReflectiveOperationException error) {
            throw new LoaderException("host.replace-first", "cannot wrap Knot's Mixin transformer: " + error, error);
        }
    }

    private static synchronized void wrap(LoaderCore core, OrnitheHost host, Object knot, Field field)
            throws IllegalAccessException {
        IMixinTransformer current = (IMixinTransformer) field.get(knot);
        if (current instanceof ReplaceFirst && ((ReplaceFirst) current).active) {
            return;
        }
        field.set(knot, new ReplaceFirst(core, host, current, knot, field));
    }

    /** Re-wraps when another transformer went around this one; this copy then passes through. */
    private void stayOutermost() {
        if (!active) {
            return;
        }
        try {
            synchronized (ReplaceFirst.class) {
                if (field.get(knot) != this) {
                    active = false;
                    wrap(core, host, knot, field);
                }
            }
        } catch (IllegalAccessException error) {
            throw new LoaderException("host.replace-first", error.toString(), error);
        }
    }

    @Override
    public byte[] transformClassBytes(String name, String transformedName, byte[] bytes) {
        boolean replaceHere = active;
        stayOutermost();
        if (replaceHere && bytes != null) {
            String internalName = transformedName.replace('.', '/');
            SEEN.add(internalName);
            byte[] replaced = replace(internalName, bytes);
            if (replaced != null) {
                bytes = replaced;
            }
        }
        return delegate.transformClassBytes(name, transformedName, bytes);
    }

    /** Whether the {@code REPLACE} phase already ran over this class as Knot defined it. */
    static boolean saw(String internalName) {
        return SEEN.contains(internalName);
    }

    /** Whether the {@code REPLACE} phase gave this game class a replacement (a jar-mod's copy). */
    static boolean replacedGame(String internalName) {
        return REPLACED.contains(internalName);
    }

    /** The class's replacement, or {@code null}. */
    private byte[] replace(String internalName, byte[] bytes) {
        boolean game = host.isGameClass(internalName);
        byte[] replaced = core.replaceAtDefinition(internalName, bytes, game);
        if (replaced != null && game && BridgePlugin.widensPackageAccess(internalName.replace('/', '.'))) {
            ClassNode node = new ClassNode();
            new ClassReader(replaced).accept(node, 0);
            NodeCopy.widen(node);
            ClassWriter writer = new ClassWriter(0);
            node.accept(writer);
            replaced = writer.toByteArray();
        }
        if (replaced != null && game) {
            replaced = FabricStart.patch(internalName, fabricTransforms(internalName, replaced));
            ReplacedClassInfo.record(replaced);
            REPLACED.add(internalName);
            JarModSuper.noteAdded(bytes, replaced);
        }
        return replaced;
    }

    /**
     * Knot's own pre-Mixin transform ({@code FabricTransformer}: the Fabric mods' access wideners) over the
     * replacement. Knot ran it over the game's class before this wrapper replaced it, and a merged JAR would
     * have given it the jar-mod's class: a widened member of a class a jar-mod replaced stays widened. A class
     * no access widener names comes back as it was.
     */
    private static byte[] fabricTransforms(String internalName, byte[] bytes) {
        if (!net.fabricmc.loader.impl.FabricLoaderImpl.INSTANCE.getClassTweaker().getTargets().contains(internalName)) {
            return bytes;
        }
        net.fabricmc.loader.impl.launch.FabricLauncher launcher = FabricLauncherBase.getLauncher();
        return net.fabricmc.loader.impl.transformer.FabricTransformer.transform(launcher.isDevelopment(),
                launcher.getEnvironmentType(), internalName.replace('/', '.'), bytes);
    }

    @Override
    public String getName() {
        return "lazuli-loader replace-first";
    }

    @Override
    public boolean isDelegationExcluded() {
        return false;
    }

    @Override
    public void audit(MixinEnvironment environment) {
        delegate.audit(environment);
    }

    @Override
    public List<String> reload(String mixinClass, ClassNode classNode) {
        return delegate.reload(mixinClass, classNode);
    }

    @Override
    public boolean computeFramesForClass(MixinEnvironment environment, String name, ClassNode classNode) {
        return delegate.computeFramesForClass(environment, name, classNode);
    }

    @Override
    public byte[] transformClass(MixinEnvironment environment, String name, byte[] classBytes) {
        return delegate.transformClass(environment, name, classBytes);
    }

    @Override
    public boolean transformClass(MixinEnvironment environment, String name, ClassNode classNode) {
        return delegate.transformClass(environment, name, classNode);
    }

    @Override
    public boolean couldTransformClass(MixinEnvironment environment, String name) {
        return delegate.couldTransformClass(environment, name);
    }

    @Override
    public byte[] generateClass(MixinEnvironment environment, String name) {
        return delegate.generateClass(environment, name);
    }

    @Override
    public boolean generateClass(MixinEnvironment environment, String name, ClassNode classNode) {
        return delegate.generateClass(environment, name, classNode);
    }

    @Override
    public IExtensionRegistry getExtensions() {
        return delegate.getExtensions();
    }
}
