package lazuria.multiplayer.game.entities;

import lazuria.multiplayer.game.joined.GroundPiles;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.wire.SyncPacket;
import net.minecraft.block.Block;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.packet.Packet;

/**
 * How many lie in a pile on the ground (rule {@code entities.pile-count}). The game tells a guest once, as it first sees the
 * pile, for in Beta little ever takes a part of one. A mod's machine does: BuildCraft's obsidian pipe draws in one after the
 * other, and a guest saw six lie where three were left. A host without mods tells of it no more than the game.
 */
final class PileCount {
    static final String KEY = "lazuria:count";
    private static Boolean mods;
    private final ItemEntity pile;
    private int told;

    PileCount(Entity entity) {
        pile = entity instanceof ItemEntity && mods() ? (ItemEntity) entity : null;
        told = pile == null ? 0 : count();
    }

    private static boolean mods() {
        if (mods == null) {
            mods = java.util.Arrays.stream(Block.BY_ID).anyMatch(block -> block != null && SideSplit.modClass(block.getClass()));
        }
        return mods;
    }

    private int count() {
        return pile.item == null ? 0 : pile.item.size;
    }

    /** The count, when it is another than its watchers know; one with nothing left goes by itself. */
    Packet update() {
        if (pile == null || count() == told || count() <= 0) {
            return null;
        }
        told = count();
        NbtCompound message = new NbtCompound();
        message.putInt(KEY, told);
        return SyncPacket.entityFields(pile.networkId, SyncPacket.nbt(message));
    }

    /** Guest: so many lie there. */
    static void take(NbtCompound message, Entity entity) {
        if (entity instanceof ItemEntity) {
            GroundPiles.told((ItemEntity) entity, message.getInt(KEY));
        }
    }
}
