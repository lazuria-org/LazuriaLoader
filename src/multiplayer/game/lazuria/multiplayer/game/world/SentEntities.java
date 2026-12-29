package lazuria.multiplayer.game.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.SyncPacket;
import lazuria.multiplayer.rules.SentPlaces;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.packet.Packet;

/**
 * What guests were last sent of each block entity, by place: its save data, and what a 1.2.5 mod says of it besides (rule
 * {@code block-entities.mod-description}).
 */
final class SentEntities {
    private static final class Last {
        final byte[] nbt;
        final byte[] description;

        Last(byte[] nbt, byte[] description) {
            this.nbt = nbt;
            this.description = description;
        }
    }

    private final SentPlaces<Last> sent = new SentPlaces<>(Payloads.on() || SideSplit.hasModBlocks());

    Set<Long> places(long chunk) {
        return sent.places(chunk);
    }

    void forget(long place) {
        sent.forget(place);
    }

    void drop(long chunk) {
        sent.drop(chunk);
    }

    /**
     * What guests are to be sent of it now, which counts as sent from then on. What a mod says of it can change alone:
     * which block is the middle one of a machine is in no save data.
     */
    List<Packet> changed(Host host, BlockEntity be, long place, byte[] nbt) {
        List<Packet> out = new ArrayList<>();
        Packet described = Payloads.description(host, be);
        byte[] now = data(described);
        Last last = sent.get(place);
        boolean saves = last == null || !Arrays.equals(nbt, last.nbt);
        boolean says = !Arrays.equals(now, last == null ? null : last.description);
        if (saves || says) {
            sent.put(place, new Last(nbt, now));
        }
        if (saves) {
            out.add(SyncPacket.blockEntity(be.x, be.y, be.z, nbt));
        }
        if (described != null && (saves || says)) {
            out.add(described);
        }
        return out;
    }

    /** All of it, for a guest that just received its chunk; the others are told of what changed since they were. */
    List<Packet> entire(Host host, BlockEntity be, long place, byte[] nbt) {
        List<Packet> out = new ArrayList<>();
        Packet described = Payloads.description(host, be);
        if (sent.get(place) == null) {
            sent.put(place, new Last(nbt, data(described)));
        }
        out.add(SyncPacket.blockEntity(be.x, be.y, be.z, nbt));
        if (described != null) {
            out.add(described);
        }
        return out;
    }

    private static byte[] data(Packet described) {
        return described instanceof SyncPacket ? ((SyncPacket) described).payload : null;
    }
}
