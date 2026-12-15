package lazuli.loader.host.ornithe;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * The injections of Fabric mods into a game class a jar-mod replaced, when several ecosystems share the
 * game. The jar-mod's copy replaces the game's code first (loader/docs/RESOLVER.md, "Class ownership"), so
 * an injection point a mod's mixin looks for in the game's code (a call, a constant, a string) may not be
 * in the copy: the jar-mod rewrote that code, and it owns it. Mixin would end the game for a required
 * injection that finds nothing; here each injection into such a class is applied as optional, and one
 * that injected nothing is named ({@code classes.jar-mod-code}) and leaves the copy's code as it is. The
 * mixins' other targets keep their requirements: the annotations are put back once the class is done. A
 * single-ecosystem launch, and a class no jar-mod replaced, are unchanged.
 */
final class JarModInjections {
    private static final String RECORD = "lazuli.loader.resolve.ids";
    /** Per class being transformed: each relaxed injector's annotation and its values before. */
    private static final Map<String, List<Relaxed>> OPEN = new ConcurrentHashMap<>();

    private JarModInjections() {
    }

    private static final class Relaxed {
        final String mixin;
        final String handler;
        final AnnotationNode annotation;
        final List<Object> values;
        final boolean required;

        Relaxed(String mixin, String handler, AnnotationNode annotation, boolean required) {
            this.mixin = mixin;
            this.handler = handler;
            this.annotation = annotation;
            this.values = annotation.values;
            this.required = required;
        }
    }

    /** Before Mixin applies the class's mixins: their injectors become optional for this class. */
    static void relax(ITargetClassContext context) {
        String target = context.getClassNode().name;
        if (System.getProperty(RECORD) == null || !ReplaceFirst.replacedGame(target)) {
            return;
        }
        List<Relaxed> relaxed = new ArrayList<>();
        try {
            for (Object mixin : MixinNodes.mixins(context)) {
                relax(MixinNodes.stateNode(mixin), defaultRequire(mixin), relaxed);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            restore(relaxed);
            System.err.println("lazuli-loader: classes.jar-mod-code: " + target + ": mixins kept as written (" + error
                    + ")");
            return;
        }
        OPEN.put(target, relaxed);
    }

    private static int defaultRequire(Object mixin) throws ReflectiveOperationException {
        Object config = ((org.spongepowered.asm.mixin.extensibility.IMixinInfo) mixin).getConfig();
        Method value = config.getClass().getMethod("getDefaultRequiredInjections");
        value.setAccessible(true);
        return (Integer) value.invoke(config);
    }

    private static void relax(ClassNode mixin, int defaultRequire, List<Relaxed> relaxed) {
        for (MethodNode method : mixin.methods) {
            if (method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                AnnotationNode injector = MixinNodes.injector(annotation);
                if (injector == null) {
                    continue;
                }
                Object require = MixinNodes.value(injector, "require");
                boolean required = require instanceof Integer && (Integer) require > -1 ? (Integer) require > 0
                        : defaultRequire > 0;
                relaxed.add(new Relaxed(mixin.name, method.name, injector, required));
                MixinNodes.optional(injector);
            }
        }
    }

    /** Once the class is done: the annotations as they were, and each required injection that found nothing, named. */
    static void finished(ClassNode target) {
        List<Relaxed> relaxed = OPEN.remove(target.name);
        if (relaxed == null) {
            return;
        }
        restore(relaxed);
        for (Relaxed injector : relaxed) {
            if (injector.required && !MixinNodes.called(target, "", injector.handler)) {
                System.err.println("lazuli-loader: classes.jar-mod-code: " + target.name + ": " + injector.mixin + "."
                        + injector.handler + " found no injection point in the jar-mod's copy; the copy's code stands");
            }
        }
    }

    private static void restore(List<Relaxed> relaxed) {
        for (Relaxed injector : relaxed) {
            injector.annotation.values = injector.values;
        }
    }
}
