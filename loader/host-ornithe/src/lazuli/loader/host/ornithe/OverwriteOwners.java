package lazuli.loader.host.ornithe;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Rule {@code classes.overwrite-owner} (loader/docs/RESOLVER.md, "Class ownership"): a method a mod's mixin
 * overwrites ({@code @Overwrite}) belongs to that mixin. Mixin refuses another mixin's injection into it unless the
 * injecting mixin's priority is above the overwrite's, and the refusal ends the game's start (Midas Touch's ice hook
 * in the ice block's break, which New Frontier Craft overwrites). Before Mixin applies a class's mixins, such an
 * injection of another mod is left out of this class, named; the overwrite stands and the injecting mixin's other
 * handlers apply. An injection Mixin would take (a higher priority) and a method nobody overwrites are unchanged.
 */
final class OverwriteOwners {
    private static final String OVERWRITE = "Lorg/spongepowered/asm/mixin/Overwrite;";
    private static final String MIXIN_ANNOTATIONS = "Lorg/spongepowered/asm/mixin/";
    /** The points Mixin lets any priority take in a merged method (they override its priority check). */
    private static final List<String> FREE_POINTS = java.util.Arrays.asList("HEAD", "RETURN", "TAIL");
    /** Per class being transformed: each handler's annotations before one was taken out. */
    private static final Map<String, List<Runnable>> OPEN = new ConcurrentHashMap<>();

    private OverwriteOwners() {
    }

    /** Before Mixin applies the class's mixins: another mod's injection into an overwritten method leaves. */
    static void before(ITargetClassContext context) {
        String target = context.getClassNode().name;
        Map<String, IMixinInfo> overwritten = new HashMap<>();
        java.util.Set<String> own = new java.util.HashSet<>();
        for (MethodNode method : context.getClassNode().methods) {
            own.add(method.name + method.desc);
        }
        List<Runnable> left = new ArrayList<>();
        try {
            for (Object each : MixinNodes.mixins(context)) {
                IMixinInfo mixin = (IMixinInfo) each;
                for (MethodNode method : MixinNodes.stateNode(mixin).methods) {
                    if (overwrites(method, own)) {
                        overwritten.put(method.name + method.desc, mixin);
                    }
                }
            }
            for (Object each : MixinNodes.mixins(context)) {
                IMixinInfo mixin = (IMixinInfo) each;
                for (MethodNode method : MixinNodes.stateNode(mixin).methods) {
                    leave(target, mixin, method, overwritten, left);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            left.forEach(Runnable::run);
            System.err.println("lazuli-loader: classes.overwrite-owner: " + target + ": injections kept as written ("
                    + error + ")");
            return;
        }
        if (!left.isEmpty()) {
            OPEN.put(target, left);
        }
    }

    /** Once the class is done: the handlers' annotations as they were, for the mixins' other targets. */
    static void after(ClassNode target) {
        List<Runnable> left = OPEN.remove(target.name);
        if (left != null) {
            left.forEach(Runnable::run);
        }
    }

    private static void leave(String target, IMixinInfo mixin, MethodNode method, Map<String, IMixinInfo> overwritten,
            List<Runnable> left) throws ReflectiveOperationException {
        if (method.visibleAnnotations == null) {
            return;
        }
        for (AnnotationNode annotation : method.visibleAnnotations) {
            AnnotationNode injector = MixinNodes.injector(annotation);
            Object selectors = injector == null ? null : MixinNodes.value(injector, "method");
            if (!(selectors instanceof List)) {
                continue;
            }
            for (Object selector : (List<?>) selectors) {
                IMixinInfo by = owner(MixinNodes.remap(mixin, String.valueOf(selector)), overwritten);
                if (by != null && by != mixin && by.getPriority() >= mixin.getPriority() && priorityBound(injector)) {
                    left.add(MixinNodes.takeOut(method, injector));
                    System.err.println("lazuli-loader: classes.overwrite-owner: " + target + ": " + mixin.getClassName()
                            + "." + method.name + " (" + mixin.getConfig().getName() + ") injects into " + selector
                            + ", which " + by.getClassName() + " (" + by.getConfig().getName()
                            + ") overwrites; the overwrite stands");
                    return;
                }
            }
        }
    }

    /** The overwrite a selector names: by name and descriptor, or by name alone when the selector has none. */
    private static IMixinInfo owner(String reference, Map<String, IMixinInfo> overwritten) {
        int owner = reference.indexOf(';');
        String selector = reference.startsWith("L") && owner > 0 && owner < reference.indexOf('(')
                ? reference.substring(owner + 1) : reference;
        String name = selector.split("[(*]", 2)[0];
        if (selector.contains("(")) {
            return overwritten.get(name + selector.substring(selector.indexOf('(')));
        }
        for (Map.Entry<String, IMixinInfo> entry : overwritten.entrySet()) {
            if (entry.getKey().startsWith(name + "(")) {
                return entry.getValue();
            }
        }
        return null;
    }

    /**
     * Whether Mixin refuses the injector's points inside a method another mixin merged: each point but a plain
     * {@code HEAD}, {@code RETURN} or {@code TAIL} (no shift) asks for a priority above the merging mixin's.
     */
    private static boolean priorityBound(AnnotationNode injector) {
        Object at = MixinNodes.value(injector, "at");
        for (Object point : at instanceof List ? (List<?>) at : java.util.Collections.singletonList(at)) {
            if (!(point instanceof AnnotationNode)) {
                return true;
            }
            Object value = MixinNodes.value((AnnotationNode) point, "value");
            Object shift = MixinNodes.value((AnnotationNode) point, "shift");
            boolean plain = shift == null || shift instanceof String[] && "NONE".equals(((String[]) shift)[1]);
            if (!plain || !FREE_POINTS.contains(value)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether a mixin method replaces the class's method: marked {@code @Overwrite}, or a concrete method of the
     * class's name and descriptor with no Mixin annotation, which Mixin merges over the class's own.
     */
    private static boolean overwrites(MethodNode method, java.util.Set<String> own) {
        boolean plain = (method.access & org.objectweb.asm.Opcodes.ACC_ABSTRACT) == 0 && !method.name.startsWith("<");
        if (method.visibleAnnotations != null) {
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.equals(OVERWRITE)) {
                    return true;
                }
                plain &= !annotation.desc.startsWith(MIXIN_ANNOTATIONS) && MixinNodes.injector(annotation) == null;
            }
        }
        return plain && own.contains(method.name + method.desc);
    }
}
