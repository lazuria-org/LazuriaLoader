package lazuria.multiplayer.game.world;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lazuria.multiplayer.game.modcode.SideSplit;
import lazuria.multiplayer.game.server.Host;
import lazuria.multiplayer.game.wire.Payloads;
import lazuria.multiplayer.game.wire.Payloads.Description;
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
        final Description description;

        Last(byte[] nbt, Description description) {
            this.nbt = nbt;
            this.description = description;
        }
    }

    // No common value until the next broadcast. The place still counts for a removal in the meantime.
    private static final Last DIFFERENT = new Last(null, null);
    private final SentPlaces<Last> sent = new SentPlaces<>(SideSplit.moddedMachines());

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
        Last last = sent.get(place);
        Description before = last == null ? null : last.description;
        Description now = Payloads.description(host, be, before);
        boolean saves = last == null || !Arrays.equals(nbt, last.nbt);
        if (!saves && now == before) {
            return java.util.Collections.emptyList();
        }
        List<Packet> out = new ArrayList<>(2);
        if (saves) {
            out.add(SyncPacket.blockEntity(be.x, be.y, be.z, nbt));
        }
        if (now != null) {
            out.add(now.packet());
        }
        sent.put(place, new Last(nbt, now));
        return out;
    }

    /** All of it, for a guest that just received its chunk; the others are told of what changed since they were. */
    List<Packet> entire(Host host, BlockEntity be, long place, byte[] nbt) {
        List<Packet> out = new ArrayList<>();
        Last last = sent.get(place);
        if (nbt == null) {
            // Another guest may get a full copy before or after this miss, even before its retry.
            sent.put(place, DIFFERENT);
            return out;
        }
        Description now = Payloads.description(host, be, last == null ? null : last.description);
        out.add(SyncPacket.blockEntity(be.x, be.y, be.z, nbt));
        if (now != null) {
            out.add(now.packet());
        }
        if (last == null) {
            sent.put(place, new Last(nbt, now));
        } else if (now != last.description || !Arrays.equals(nbt, last.nbt)) {
            // A second guest may have caught a change that is over by the next scan.
            sent.put(place, DIFFERENT);
        }
        return out;
    }
}
