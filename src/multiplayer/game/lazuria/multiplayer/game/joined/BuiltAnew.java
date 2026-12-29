package lazuria.multiplayer.game.joined;

import java.lang.reflect.Field;
import lazuria.multiplayer.rules.ToldNumbers;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;

/** Guest: a machine built anew from the host's save data keeps the numbers it leaves out, as the host last told them. */
public final class BuiltAnew {
    private static final ToldNumbers<BlockEntity> NUMBERS = new ToldNumbers<>();

    private BuiltAnew() {
    }

    public static void told(BlockEntity machine, Field field, Object value) {
        NUMBERS.told(machine, field, value);
    }

    /** The machine of that save data, in the place of {@code existing}, null for none. */
    static BlockEntity of(BlockEntity existing, NbtCompound nbt) {
        if (existing == null || !NUMBERS.any(existing) || !GuestWorld.sameKind(existing, nbt)) {
            return BlockEntity.fromNbt(nbt);
        }
        BlockEntity anew;
        try {
            anew = existing.getClass().getConstructor().newInstance(); // as the game makes the class of its id
        } catch (ReflectiveOperationException unmade) {
            return BlockEntity.fromNbt(nbt);
        }
        NUMBERS.lay(existing, anew);
        anew.readNbt(nbt);
        return anew;
    }
}
