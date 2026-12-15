package lazuli.loader.host.ornithe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * The mixins of a game class as Mixin holds them while it applies them: their class nodes (the ones Mixin reads
 * injectors from, not copies), their injector annotations and the names their refmaps give. The class ownership rules
 * (loader/docs/RESOLVER.md, "Class ownership") read and change injectors through it before Mixin applies a class.
 */
final class MixinNodes {
    private static final String[] INJECTORS = {"Lorg/spongepowered/asm/mixin/injection/",
        "Lcom/llamalad7/mixinextras/injector/"};

    private MixinNodes() {
    }

    /** The mixins Mixin is about to apply to the context's class, in the order it applies them. */
    static Collection<?> mixins(ITargetClassContext context) throws ReflectiveOperationException {
        Field field = context.getClass().getDeclaredField("mixins");
        field.setAccessible(true);
        return (Collection<?>) field.get(context);
    }

    /** The class node Mixin reads a mixin's injectors from when it applies them (not a copy). */
    static ClassNode stateNode(Object mixin) throws ReflectiveOperationException {
        Method state = mixin.getClass().getDeclaredMethod("getState");
        state.setAccessible(true);
        Object held = state.invoke(mixin);
        Field node = held.getClass().getDeclaredField("classNode");
        node.setAccessible(true);
        return (ClassNode) node.get(held);
    }

    /** A reference as Mixin reads it: through the mixin's refmap when its config has one. */
    static String remap(IMixinInfo mixin, String reference) throws ReflectiveOperationException {
        Object config = mixin.getConfig();
        Method mapper = config.getClass().getMethod("getReferenceMapper");
        mapper.setAccessible(true);
        Object refmap = mapper.invoke(config);
        if (refmap == null) {
            return reference;
        }
        Method remap = refmap.getClass().getMethod("remap", String.class, String.class);
        remap.setAccessible(true);
        Object mapped = remap.invoke(refmap, mixin.getClassRef(), reference);
        return mapped == null ? reference : (String) mapped;
    }

    /** Makes an injector optional ({@code require = 0}) in a new list of values; the old list stays as it was. */
    static void optional(AnnotationNode injector) {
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

    /**
     * Takes a handler's injector out of its annotations, so Mixin merges the handler as a plain method and injects
     * nothing for it; the returned task puts the annotations back, for the mixin's other targets.
     */
    static Runnable takeOut(MethodNode handler, AnnotationNode injector) {
        List<AnnotationNode> before = handler.visibleAnnotations;
        List<AnnotationNode> kept = new ArrayList<>();
        for (AnnotationNode annotation : before) {
            if (injector(annotation) != injector) {
                kept.add(annotation);
            }
        }
        handler.visibleAnnotations = kept;
        return () -> handler.visibleAnnotations = before;
    }

    /**
     * Whether the class calls the handler: Mixin merges it under its own name or under the injector's prefix
     * ({@code redirect$}, {@code handler$}, ...) and an id. With a prefix, only a handler merged with it counts: a
     * mixin may hold an {@code @Inject} and a {@code @Redirect} handler of one name. A call from the handler's own
     * bridge (MixinExtras' {@code <handler>$mixinextras$bridge$<n>}, made for sugar parameters) is no injection.
     */
    static boolean called(ClassNode target, String prefix, String handler) {
        for (MethodNode method : target.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                String name = insn instanceof MethodInsnNode ? ((MethodInsnNode) insn).name : "";
                boolean merged = name.startsWith(prefix) && name.endsWith("$" + handler);
                boolean bridge = method.name.startsWith(name + "$");
                if (!bridge && (merged || prefix.isEmpty() && name.equals(handler))) {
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
    static AnnotationNode injector(AnnotationNode annotation) {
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

    static Object value(AnnotationNode annotation, String key) {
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
