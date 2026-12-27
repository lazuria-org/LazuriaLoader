package lazuli.loader.tool.worldkit.game;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWithBlockEntity;
import net.minecraft.block.entity.BlockEntity;

/**
 * Whether a block of a block-entity class makes one at a metadata. A Forge 1.2.5 block (through the 1.2.5 bridge)
 * makes it per metadata through its own {@code getBlockEntity(metadata)}, and a block whose factory gives none
 * (Thaumcraft's wood and leaves, whose plain kinds have no block entity) has none to make: the kit leaves such a block
 * placed. Asked only when a placed block of such a class holds no block entity.
 */
final class BlockEntityMetas {
    private BlockEntityMetas() {
    }

    /** Whether the block's own factory gives a block entity at the metadata; true when it cannot be asked. */
    static boolean makes(Block block, int meta) {
        try {
            // the mod's own classes only: the game's block classes carry other mods' additions
            for (Class<?> type = block.getClass(); type != null && type != BlockWithBlockEntity.class;
                    type = type.getSuperclass()) {
                for (Method method : type.getDeclaredMethods()) {
                    Class<?>[] args = method.getParameterTypes();
                    if (Modifier.isPublic(method.getModifiers()) && args.length == 1 && args[0] == int.class
                            && BlockEntity.class.isAssignableFrom(method.getReturnType())) {
                        method.setAccessible(true); // declared public, in a class that may not be
                        return method.invoke(block, meta) != null;
                    }
                }
            }
            for (Method method : BlockWithBlockEntity.class.getDeclaredMethods()) {
                if (method.getParameterTypes().length == 0 && Modifier.isAbstract(method.getModifiers())
                        && BlockEntity.class.isAssignableFrom(method.getReturnType())) {
                    method.setAccessible(true);
                    return method.invoke(block) != null;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            return true;
        }
        return true;
    }
}
