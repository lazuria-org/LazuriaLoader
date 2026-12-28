package lazuria.multiplayer.game.joined;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;
import lazuria.multiplayer.rules.RemadePart;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.world.World;

/**
 * Reads the host's data into a block entity that stays, the one the guest's open screen works on (rule
 * {@code guest.block-entity-rebuilt}). A mod may make a part of it anew each time it reads and give the part its world
 * only as the block entity starts: BuildCraft's pipe inside its block entity, which then had none, and the first item
 * drawn in it stopped the guest. A part made anew keeps the world the one before it had.
 */
final class StandingData {
    /** How deep parts are followed: a pipe, then its transport and its logic. */
    private static final int DEPTH = 3;

    private StandingData() {
    }

    static void read(BlockEntity entity, NbtCompound nbt) {
        Map<Field, Object> before = parts(entity);
        entity.readNbt(nbt);
        for (Map.Entry<Field, Object> part : before.entrySet()) {
            RemadePart.keep(part.getValue(), RemadePart.value(part.getKey(), entity), World.class, DEPTH);
        }
    }

    private static Map<Field, Object> parts(BlockEntity entity) {
        Map<Field, Object> out = new LinkedHashMap<>();
        for (Class<?> type = entity.getClass(); type != null && ShownEntity.ofMod(type); type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                Object part = RemadePart.reference(field) ? RemadePart.value(field, entity) : null;
                if (part != null && !(part instanceof BlockEntity) && ShownEntity.ofMod(part.getClass())) {
                    out.put(field, part);
                }
            }
        }
        return out;
    }
}
