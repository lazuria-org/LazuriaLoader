package lazuli.loader.host.ornithe;

import java.util.List;
import java.util.Set;
import lazuli.loader.core.LoaderCore;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The bridge from Mixin to the core's pipeline. It adds one empty mixin that names every game
 * class of the runtime namespace ({@link #getMixins}); {@link #shouldApplyMixin} keeps it only for the classes the core may change, and
 * {@link #postApply} runs the pipeline over each of them. Loading the config boots the core, before
 * the first game class is defined.
 */
public final class BridgePlugin implements IMixinConfigPlugin {
    private LoaderCore core;

    @Override
    public void onLoad(String mixinPackage) {
        OrnitheHost host = new OrnitheHost();
        core = LoaderCore.boot(host);
        ReplaceFirst.install(core, host);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return core.gameTargets().contains(targetClassName.replace('.', '/'));
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    /**
     * The empty mixins whose targets are the game classes and interfaces in the runtime namespace:
     * {@code GameClasses} and {@code GameInterfaces} under intermediary names, with the suffix
     * {@code Official} under official names.
     */
    @Override
    public List<String> getMixins() {
        String suffix = OrnitheHost.official(core.mappings().runtimeNamespace()) ? "Official" : "";
        return java.util.Arrays.asList("GameClasses" + suffix, "GameInterfaces" + suffix);
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        ClassWriter writer = new ClassWriter(0);
        targetClass.accept(writer);
        byte[] changed = core.transformGame(targetClass.name, writer.toByteArray(), ReplaceFirst.saw(targetClass.name));
        if (changed != null) {
            ClassNode replacement = new ClassNode();
            new ClassReader(changed).accept(replacement, 0);
            NodeCopy.into(replacement, targetClass);
            if (widensPackageAccess(targetClassName)) {
                NodeCopy.widen(targetClass);
            }
        }
    }

    /**
     * Whether Fabric widens this game class's package access (Calamus on Beta: the game's classes
     * left the default package). Fabric does it before Mixin, so a class the pipeline replaced gets
     * the same widening again, as every other game class has it.
     */
    static boolean widensPackageAccess(String className) {
        return FabricLoaderImpl.INSTANCE.getGameProvider().getBuiltinTransforms(className)
                .contains(GameProvider.BuiltinTransform.WIDEN_ALL_PACKAGE_ACCESS)
                && FabricLauncherBase.getLauncher().getMappingConfiguration().requiresPackageAccessHack();
    }
}
