package lazuli.loader.host.ornithe;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.Map;
import lazuli.loader.spi.LoaderException;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

/**
 * Mixin's metadata of a class the {@code REPLACE} phase replaced. Mixin reads a class's methods,
 * fields and access ({@link ClassInfo}) from the bytes Knot finds on the class path, the game's own
 * class, while its mixins are applied to the replaced one; a mixin that needs the target's metadata
 * (a local variable table it generates) then looks for a member the replacement changed (a jar-mod
 * that made a private method public) and fails. Recording the replacement's metadata in Mixin's
 * cache makes Mixin see the class it transforms.
 */
final class ReplacedClassInfo {
    private static Map<String, ClassInfo> cache;
    private static Constructor<ClassInfo> create;

    private ReplacedClassInfo() {
    }

    /** Records the metadata of the replaced class, read from its final bytes. */
    static synchronized void record(byte[] replaced) {
        try {
            if (cache == null) {
                Field field = ClassInfo.class.getDeclaredField("cache");
                field.setAccessible(true);
                @SuppressWarnings("unchecked")
                Map<String, ClassInfo> map = (Map<String, ClassInfo>) field.get(null);
                Constructor<ClassInfo> constructor = ClassInfo.class.getDeclaredConstructor(ClassNode.class);
                constructor.setAccessible(true);
                cache = map;
                create = constructor;
            }
            ClassNode node = new ClassNode();
            new ClassReader(replaced).accept(node, 0);
            cache.put(node.name, create.newInstance(node));
        } catch (ReflectiveOperationException | RuntimeException error) {
            throw new LoaderException("host.class-info", "cannot record Mixin's metadata of a replaced class: " + error,
                    error);
        }
    }
}
