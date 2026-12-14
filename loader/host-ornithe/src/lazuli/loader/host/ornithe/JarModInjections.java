package lazuli.loader.host.ornithe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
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
    private static final String[] INJECTORS = {"Lorg/spongepowered/asm/mixin/injection/",
        "Lcom/llamalad7/mixinextras/injector/"};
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
            Field field = context.getClass().getDeclaredField("mixins");
            field.setAccessible(true);
            for (Object mixin : (Collection<?>) field.get(context)) {
                Method state = mixin.getClass().getDeclaredMethod("getState");
                state.setAccessible(true);
                Object held = state.invoke(mixin);
                Field node = held.getClass().getDeclaredField("classNode");
                node.setAccessible(true);
                relax((ClassNode) node.get(held), defaultRequire(mixin), relaxed);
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
                AnnotationNode injector = injector(annotation);
                if (injector == null) {
                    continue;
                }
                Object require = value(injector, "require");
                boolean required = require instanceof Integer && (Integer) require > -1 ? (Integer) require > 0
                        : defaultRequire > 0;
                relaxed.add(new Relaxed(mixin.name, method.name, injector, required));
                List<Object> values = injector.values == null ? new ArrayList<>() : new ArrayList<>(injector.values);
                int at = values.indexOf("require");
                if (at >= 0 && at % 2 == 0) {
                    values.set(at + 1, 0);
                } else {
                    values.add("require");
                    values.add(0);
                }
                injector.values = values;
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
            if (injector.required && !called(target, injector.handler)) {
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

    /** Whether the class calls the handler: Mixin merges it under its own name or a prefixed one. */
    private static boolean called(ClassNode target, String handler) {
        for (MethodNode method : target.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode && (((MethodInsnNode) insn).name.equals(handler)
                        || ((MethodInsnNode) insn).name.endsWith("$" + handler))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The injector annotation of a handler: the annotation itself, or the one MixinExtras' wrapper (a handler
     * with sugar parameters) holds as its {@code original}; null for any other annotation.
     */
    private static AnnotationNode injector(AnnotationNode annotation) {
        Object original = value(annotation, "original");
        if (annotation.desc.startsWith("Lcom/llamalad7/mixinextras/") && original instanceof AnnotationNode) {
            return injector((AnnotationNode) original);
        }
        String desc = annotation.desc;
        for (String prefix : INJECTORS) {
            if (desc.startsWith(prefix) && !desc.endsWith("/At;") && !desc.endsWith("/Slice;")
                    && !desc.endsWith("/Desc;") && !desc.endsWith("/Coerce;") && !desc.endsWith("/Group;")) {
                return annotation;
            }
        }
        return null;
    }

    private static Object value(AnnotationNode annotation, String key) {
        if (annotation.values == null) {
            return null;
        }
        for (int i = 0; i + 1 < annotation.values.size(); i += 2) {
            if (key.equals(annotation.values.get(i))) {
                return annotation.values.get(i + 1);
            }
        }
        return null;
    }
}
