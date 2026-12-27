package lazuli.loader.host.ornithe;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import lazuli.loader.core.LoaderCore;
import lazuli.loader.core.pipeline.JarModSuper;
import lazuli.loader.core.pipeline.MixinAbstracts;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/**
 * Runs the core's pipeline over a game class once all of its mixins are in, the late ones
 * included. MixinExtras applies its late injectors ({@code @WrapOperation} and kin) in its own
 * extension's {@code postApply}, after the config plugins' {@code postApply}; a pipeline that
 * rewrote the class before that would leave those injectors pointing at instructions no longer in
 * the class, and they would drop without a word. MixinExtras registers its extensions after the
 * loader boots, so before each class this extension moves itself to the end of the active ones.
 */
final class PipelineExtension implements IExtension {
    /** Set when several ecosystems share the game. */
    private static final String RECORD = "lazuli.loader.resolve.ids";
    private final LoaderCore core;
    private Extensions extensions;

    private PipelineExtension(LoaderCore core) {
        this.core = core;
    }

    /** Adds the extension after the ones already registered, MixinExtras' among them. */
    static void install(LoaderCore core) {
        PipelineExtension extension = new PipelineExtension(core);
        try {
            IMixinTransformer transformer =
                    (IMixinTransformer) MixinEnvironment.getDefaultEnvironment().getActiveTransformer();
            Extensions extensions = (Extensions) transformer.getExtensions();
            extension.extensions = extensions;
            append(extensions, "extensions", extension);
            append(extensions, "activeExtensions", extension);
        } catch (ReflectiveOperationException | ClassCastException | NullPointerException e) {
            throw new IllegalStateException("cannot register the loader's pipeline with Mixin", e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void append(Extensions extensions, String name, IExtension extension)
            throws ReflectiveOperationException {
        Field field = Extensions.class.getDeclaredField(name);
        field.setAccessible(true);
        List<IExtension> current = (List<IExtension>) field.get(extensions);
        List<IExtension> next = new ArrayList<>(current == null ? java.util.Collections.<IExtension>emptyList() : current);
        next.remove(extension);
        next.add(extension);
        if (current instanceof ArrayList && name.equals("extensions")) {
            current.clear();
            current.addAll(next);
        } else {
            // a fresh list for the active ones: Mixin may be walking the old one right now
            field.set(extensions, java.util.Collections.unmodifiableList(next));
        }
    }

    @Override
    public boolean checkActive(MixinEnvironment environment) {
        return true;
    }

    @Override
    public void preApply(ITargetClassContext context) {
        List<IExtension> active = extensions.getActiveExtensions();
        if (active.isEmpty() || active.get(active.size() - 1) != this) {
            try {
                append(extensions, "activeExtensions", this);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("cannot keep the loader's pipeline after MixinExtras", e);
            }
        }
        AchievementsOwner.keepOut(context);
        JarModInjections.relax(context);
        RedirectOwners.before(context);
        OverwriteOwners.before(context);
        PacketSides.before(context);
        MixinStateFirst.before(context.getClassNode());
        JarModSuper.before(context.getClassNode());
        if (System.getProperty(RECORD) != null) {
            MixinAbstracts.before(context.getClassNode());
        }
    }

    @Override
    public void postApply(ITargetClassContext context) {
        ClassNode target = context.getClassNode();
        PacketSides.after(target);
        OverwriteOwners.after(target);
        RedirectOwners.after(target);
        JarModInjections.finished(target);
        MixinStateFirst.after(target);
        JarModSuper.after(target);
        MixinAbstracts.after(target);
        if (!core.gameTargets().contains(target.name)) {
            return;
        }
        ClassWriter writer = new ClassWriter(0);
        target.accept(writer);
        byte[] changed = core.transformGame(target.name, writer.toByteArray(), ReplaceFirst.saw(target.name));
        if (changed != null) {
            ClassNode replacement = new ClassNode();
            new ClassReader(changed).accept(replacement, 0);
            NodeCopy.into(replacement, target);
            if (BridgePlugin.widensPackageAccess(target.name.replace('/', '.'))) {
                NodeCopy.widen(target);
            }
        }
    }

    @Override
    public void export(MixinEnvironment environment, String name, boolean force, ClassNode classNode) {
    }
}
