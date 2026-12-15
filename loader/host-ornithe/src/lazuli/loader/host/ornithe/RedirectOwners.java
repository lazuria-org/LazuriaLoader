package lazuli.loader.host.ornithe;

import java.util.ArrayList;
import java.util.Collections;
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
 * Rule {@code classes.redirect-owner} (loader/docs/RESOLVER.md, "Class ownership"): a call that mixins of two mods
 * redirect belongs to the redirect Mixin applies first. Mixin replaces a call once; a later redirect of the same call
 * finds nothing and, when required, ends the game's start (MinecraftCapes' cape texture after Customizable Player
 * Models'). Before Mixin applies a class's mixins, a redirect whose call (method, kind and target member, read through
 * its mixin's refmap) an earlier mixin of another mod also redirects is applied as optional; once the class is done,
 * one that redirected nothing is named with the redirect that holds the call. A redirect no other mod's redirect
 * contests is unchanged, so a launch whose redirects never meet runs as before.
 */
final class RedirectOwners {
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    /** Per class being transformed: each contested redirect made optional, with its values before. */
    private static final Map<String, List<Contested>> OPEN = new ConcurrentHashMap<>();

    private RedirectOwners() {
    }

    private static final class Contested {
        final String handler;
        final String label;
        final String holder;
        final AnnotationNode annotation;
        final List<Object> values;

        Contested(String handler, String label, String holder, AnnotationNode annotation) {
            this.handler = handler;
            this.label = label;
            this.holder = holder;
            this.annotation = annotation;
            this.values = annotation.values;
        }
    }

    /** Before Mixin applies the class's mixins: a redirect of a call an earlier mod redirects becomes optional. */
    static void before(ITargetClassContext context) {
        String target = context.getClassNode().name;
        Map<String, String[]> first = new HashMap<>();
        List<Contested> contested = new ArrayList<>();
        try {
            for (Object each : MixinNodes.mixins(context)) {
                IMixinInfo mixin = (IMixinInfo) each;
                String config = mixin.getConfig().getName();
                for (MethodNode method : MixinNodes.stateNode(mixin).methods) {
                    AnnotationNode redirect = redirect(method);
                    if (redirect == null) {
                        continue;
                    }
                    String label = mixin.getClassName() + "." + method.name + " (" + config + ")";
                    for (String call : calls(mixin, redirect)) {
                        String[] holder = first.get(call);
                        if (holder == null) {
                            first.put(call, new String[] {config, label});
                        } else if (!holder[0].equals(config)) {
                            contested.add(new Contested(method.name, label, holder[1], redirect));
                            MixinNodes.optional(redirect);
                            break;
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            restore(contested);
            System.err.println("lazuli-loader: classes.redirect-owner: " + target + ": redirects kept as written ("
                    + error + ")");
            return;
        }
        if (!contested.isEmpty()) {
            OPEN.put(target, contested);
        }
    }

    /** Once the class is done: the annotations as they were, and each contested redirect that took nothing, named. */
    static void after(ClassNode target) {
        List<Contested> contested = OPEN.remove(target.name);
        if (contested == null) {
            return;
        }
        restore(contested);
        for (Contested redirect : contested) {
            if (!MixinNodes.called(target, "redirect$", redirect.handler)) {
                System.err.println("lazuli-loader: classes.redirect-owner: " + target.name + ": " + redirect.label
                        + " redirects a call " + redirect.holder + " redirected first; the first redirect stands");
            }
        }
    }

    private static AnnotationNode redirect(MethodNode method) {
        if (method.visibleAnnotations == null) {
            return null;
        }
        for (AnnotationNode annotation : method.visibleAnnotations) {
            AnnotationNode injector = MixinNodes.injector(annotation);
            if (injector != null && REDIRECT.equals(injector.desc)) {
                return injector;
            }
        }
        return null;
    }

    /** The redirect's calls: each target method's name, the point's kind and its member without the owner. */
    private static List<String> calls(IMixinInfo mixin, AnnotationNode redirect) throws ReflectiveOperationException {
        Object at = MixinNodes.value(redirect, "at");
        if (at instanceof List && ((List<?>) at).size() == 1) {
            at = ((List<?>) at).get(0);
        }
        Object methods = MixinNodes.value(redirect, "method");
        if (!(at instanceof AnnotationNode) || !(methods instanceof List)) {
            return Collections.emptyList();
        }
        Object kind = MixinNodes.value((AnnotationNode) at, "value");
        Object member = MixinNodes.value((AnnotationNode) at, "target");
        if (!(member instanceof String)) {
            return Collections.emptyList();
        }
        String called = withoutOwner(MixinNodes.remap(mixin, (String) member));
        List<String> calls = new ArrayList<>();
        for (Object selector : (List<?>) methods) {
            String name = withoutOwner(MixinNodes.remap(mixin, String.valueOf(selector)));
            calls.add(name.split("[(:]", 2)[0] + " " + kind + " " + called);
        }
        return calls;
    }

    private static String withoutOwner(String member) {
        int end = member.indexOf(';');
        return member.startsWith("L") && end > 0 ? member.substring(end + 1) : member;
    }

    private static void restore(List<Contested> contested) {
        for (Contested redirect : contested) {
            redirect.annotation.values = redirect.values;
        }
    }
}
