package lazuria.fabric;

import java.util.List;
import java.util.Set;
import lazuria.core.LoaderCore;
import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.game.GameProvider;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The bridge from Mixin to the core's pipeline. It adds one empty mixin that names every game
 * class of the runtime namespace ({@link #getMixins}); {@link #shouldApplyMixin} keeps it only for the classes the core may change, and
 * {@link PipelineExtension} runs the pipeline over each of them. Loading the config boots the core, before
 * the first game class is defined.
 */
public final class BridgePlugin implements IMixinConfigPlugin {
    private LoaderCore core;

    @Override
    public void onLoad(String mixinPackage) {
        OrnitheHost host = new OrnitheHost();
        StartedFirst.check(host.environment().modsDir());
        try {
            core = LoaderCore.boot(host);
        } catch (lazuria.api.LoaderException refused) {
            // Mixin only logs what a config plugin throws and goes on without it: the game would start
            // without its mods. A refused boot stops the process instead (the report is already written).
            System.err.println("lazuria-loader: the boot stopped: " + refused.getMessage());
            System.err.flush();
            System.exit(1);
        }
        ReplaceFirst.install(core, host);
        PipelineExtension.install(core);
        ForeignEntrypoints.leaveOut(BridgePlugin.class.getClassLoader());
        ClassicContainer.addClassicMod(BridgePlugin.class.getClassLoader());
        AgentJars.show();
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

    /** Nothing here: {@link PipelineExtension} runs the pipeline once MixinExtras' late injectors are in. */
    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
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
