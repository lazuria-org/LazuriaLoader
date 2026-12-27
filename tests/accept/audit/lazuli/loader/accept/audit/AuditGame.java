package lazuli.loader.accept.audit;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.TreeSet;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;

/**
 * The audit's game process: the loader's launch step, then Knot for the client as the dedicated host
 * starts it, then every class a mod's mixin config targets defined (not initialised), so Mixin applies
 * each mixin once. Failures are printed by {@link AuditLog}; a class that still cannot be defined is
 * an {@code AUDIT class} line. Ends with an {@code AUDIT done} line and exits.
 */
public final class AuditGame {
    private AuditGame() {
    }

    public static void main(String[] args) throws Throwable {
        Path dir = Path.of(args[0]).toAbsolutePath();
        Class.forName("lazuli.loader.launch.Launch").getMethod("prepare", Path.class, boolean.class)
                .invoke(null, dir, false);
        Class<?> envType = Class.forName("net.fabricmc.api.EnvType");
        Class<?> knot = Class.forName("net.fabricmc.loader.impl.launch.knot.Knot");
        Object instance = knot.getConstructor(envType).newInstance(envType.getField("CLIENT").get(null));
        ClassLoader loader = (ClassLoader) knot.getMethod("init", String[].class).invoke(instance,
                (Object) new String[] {"--gameDir", dir.toString()});
        Thread.currentThread().setContextClassLoader(loader);
        Class.forName("net.minecraft.client.Minecraft", false, loader);
        TreeSet<String> targets = new TreeSet<>();
        Object transformer = MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
        Object processor = field(transformer, "processor");
        for (Object config : (List<?>) field(processor, "configs")) {
            IMixinConfig mixins = (IMixinConfig) config;
            if (!mixins.getName().startsWith("lazuli-loader")) {
                targets.addAll(mixins.getTargets());
            }
        }
        int failed = 0;
        for (String target : targets) {
            try {
                Class.forName(target, false, loader);
            } catch (Throwable error) {
                failed++;
                StringBuilder chain = new StringBuilder();
                for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                    chain.append(cause.getClass().getSimpleName()).append(": ")
                            .append(String.valueOf(cause.getMessage()).replace('\n', ' ')).append(" <- ");
                }
                System.out.println("AUDIT\tclass\t" + target + "\t" + chain);
            }
        }
        System.out.println("AUDIT\tdone\t" + targets.size() + " targets\t" + failed + " classes not defined");
        System.out.flush();
        System.exit(0);
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
}
