package lazuria.multiplayer.game.joined;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lazuria.multiplayer.rules.RemadePart;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.world.World;

/**
 * The block entities near one built anew from the host's data that hold it in a field: they hold the new one from then
 * on (rule {@code guest.block-entity-followed}). In single player a block entity stays the same object as long as its
 * block stands, so a mod's machine of many blocks keeps its middle one in the others: Railcraft's water tank showed a
 * guest no water, and its rock crusher no progress, once the middle one had been built anew.
 */
final class Followers {
    /** The blocks a machine of many reaches, at most. */
    private static final int REACH = 16;
    private static final Map<Class<?>, List<Field>> FIELDS = new HashMap<>();

    private Followers() {
    }

    static void follow(World world, BlockEntity old, BlockEntity now) {
        for (Object o : ((List<?>) world.blockEntities).toArray()) { // a mod's thread may add one meanwhile
            BlockEntity near = (BlockEntity) o;
            if (near != now && Math.abs(near.x - now.x) <= REACH && Math.abs(near.y - now.y) <= REACH
                    && Math.abs(near.z - now.z) <= REACH) {
                RemadePart.follow(FIELDS.computeIfAbsent(near.getClass(), Followers::fields), near, old, now);
            }
        }
    }

    /** The fields of a mod's class that may hold a block entity. */
    private static List<Field> fields(Class<?> of) {
        List<Field> out = new ArrayList<>();
        for (Class<?> type = of; type != BlockEntity.class && ShownEntity.ofMod(type); type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (RemadePart.reference(field)
                        && (BlockEntity.class.isAssignableFrom(field.getType()) || field.getType().isInterface())) {
                    out.add(field);
                }
            }
        }
        return out;
    }
}
